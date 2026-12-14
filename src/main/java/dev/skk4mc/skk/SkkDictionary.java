package dev.skk4mc.skk;

import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** SKK辞書（システム辞書 + 学習する個人辞書）。 */
public final class SkkDictionary {
    private volatile Map<String, List<String>> system = new HashMap<>();
    private final Map<String, List<String>> user = new LinkedHashMap<>();
    private final Path userFile;
    private final Consumer<String> log;

    public SkkDictionary(Path userFile, Consumer<String> log) {
        this.userFile = userFile;
        this.log = log;
    }

    /** 同梱辞書と dictDir 内の辞書を読み込む（別スレッドから呼んでよい）。 */
    public void loadAll(InputStream builtin, Path dictDir) {
        Map<String, List<String>> map = new HashMap<>();
        try {
            if (builtin != null) try (builtin) { parse(builtin.readAllBytes(), map, "builtin"); }
            if (dictDir != null && Files.isDirectory(dictDir)) {
                try (DirectoryStream<Path> ds = Files.newDirectoryStream(dictDir)) {
                    List<Path> files = new ArrayList<>();
                    ds.forEach(files::add);
                    files.sort(null);
                    for (Path p : files) {
                        if (!Files.isRegularFile(p)) continue;
                        parse(Files.readAllBytes(p), map, p.getFileName().toString());
                    }
                }
            }
        } catch (IOException e) {
            log.accept("辞書の読み込みに失敗: " + e);
        }
        system = map;
        log.accept("SKK辞書を読み込みました: " + map.size() + " 見出し");
        if (userFile != null && Files.exists(userFile)) {
            try {
                Map<String, List<String>> u = new LinkedHashMap<>();
                parse(Files.readAllBytes(userFile), u, "user");
                synchronized (user) { u.forEach((k, v) -> user.putIfAbsent(k, v)); }
            } catch (IOException e) {
                log.accept("個人辞書の読み込みに失敗: " + e);
            }
        }
    }

    public void parse(byte[] bytes, Map<String, List<String>> into, String name) {
        String text = decode(bytes, name);
        if (text == null) return;
        int n = 0;
        for (String line : text.split("\r?\n")) {
            if (line.isEmpty() || line.startsWith(";")) continue;
            int sp = line.indexOf(" /");
            if (sp <= 0) continue;
            String key = line.substring(0, sp);
            List<String> list = into.computeIfAbsent(key, k -> new ArrayList<>());
            for (String raw : line.substring(sp + 2).split("/")) {
                if (raw.isEmpty() || raw.startsWith("[")) continue;
                int semi = raw.indexOf(';');
                String c = semi >= 0 ? raw.substring(0, semi) : raw;
                c = decodeLisp(c);
                if (c != null && !c.isEmpty() && !list.contains(c)) list.add(c);
            }
            n++;
        }
        log.accept("  " + name + ": " + n + " 行");
    }

    private String decode(byte[] bytes, String name) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException notUtf8) {
            if (Charset.isSupported("EUC-JP")) return new String(bytes, Charset.forName("EUC-JP"));
            log.accept(name + " はUTF-8ではなく、このJavaではEUC-JPを読めません。UTF-8に変換して置いてください。");
            return null;
        }
    }

    /** (concat "...\057...") 形式だけ解釈し、他のLisp式は捨てる。 */
    private static String decodeLisp(String c) {
        if (!c.startsWith("(")) return c;
        if (!c.startsWith("(concat \"") || !c.endsWith("\")")) return null;
        String s = c.substring(9, c.length() - 2).replace("\" \"", "");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 3 < s.length() && s.substring(i + 1, i + 4).matches("[0-7]{3}")) {
                b.append((char) Integer.parseInt(s.substring(i + 1, i + 4), 8));
                i += 3;
            } else if (ch == '\\' && i + 1 < s.length()) {
                b.append(s.charAt(++i));
            } else b.append(ch);
        }
        return b.toString();
    }

    public List<String> lookup(String key) {
        List<String> out = new ArrayList<>();
        synchronized (user) {
            List<String> u = user.get(key);
            if (u != null) out.addAll(u);
        }
        List<String> s = system.get(key);
        if (s != null) for (String c : s) if (!out.contains(c)) out.add(c);
        return out;
    }

    /** 確定した候補を個人辞書の先頭へ（学習）。 */
    public void learn(String key, String word) {
        synchronized (user) {
            List<String> l = user.remove(key);
            if (l == null) l = new ArrayList<>();
            l.remove(word);
            l.add(0, word);
            // 新しく使ったキーを先頭側に
            Map<String, List<String>> copy = new LinkedHashMap<>();
            copy.put(key, l);
            copy.putAll(user);
            user.clear();
            user.putAll(copy);
        }
        save();
    }

    private void save() {
        if (userFile == null) return;
        try {
            Files.createDirectories(userFile.getParent());
            Path tmp = userFile.resolveSibling(userFile.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                w.write(";; -*- mode: fundamental; coding: utf-8 -*-\n;; okuri-ari entries.\n");
                synchronized (user) {
                    for (var e : user.entrySet()) if (isOkuriAri(e.getKey())) w.write(line(e.getKey(), e.getValue()));
                    w.write(";; okuri-nasi entries.\n");
                    for (var e : user.entrySet()) if (!isOkuriAri(e.getKey())) w.write(line(e.getKey(), e.getValue()));
                }
            }
            Files.move(tmp, userFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.accept("個人辞書の保存に失敗: " + e);
        }
    }

    private static String line(String key, List<String> words) {
        StringBuilder b = new StringBuilder(key).append(" /");
        for (String w : words) {
            if (w.contains("/") || w.contains(";"))
                w = "(concat \"" + w.replace("/", "\\057").replace(";", "\\073") + "\")";
            b.append(w).append('/');
        }
        return b.append('\n').toString();
    }

    private static boolean isOkuriAri(String key) {
        if (key.length() < 2) return false;
        char last = key.charAt(key.length() - 1);
        return last >= 'a' && last <= 'z' && key.charAt(0) > 0x7F;
    }
}
