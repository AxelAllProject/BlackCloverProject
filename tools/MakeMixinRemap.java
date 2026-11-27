import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.GZIPInputStream;

/**
 * Outil de developpement : genere un fichier SRG (noms SRG -> noms officiels) pour que les mixins
 * des mods dependants (GeckoLib) s'appliquent dans `gradlew runClient`.
 * Entrees : official->obf (tsrg2, .gz) et obf->srg (tsrg2). Sortie : fichier au format SRG (FD:/MD:).
 * Usage : java MakeMixinRemap.java <official-obf.tsrg.gz> <joined.tsrg> <sortie.srg>
 */
public class MakeMixinRemap {
    record Member(String name, String desc) {}

    public static void main(String[] a) throws IOException {
        // 1) official -> obf
        Map<String, String> clsOffToObf = new HashMap<>();
        Map<String, Map<String, String>> methOffToObf = new HashMap<>(); // offClass -> "name desc" -> obfName
        Map<String, Map<String, String>> fieldOffToObf = new HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(new FileInputStream(a[0])), StandardCharsets.UTF_8))) {
            String line, cls = null;
            r.readLine();
            while ((line = r.readLine()) != null) {
                if (line.startsWith("\t\t")) continue;
                String[] p = line.trim().split(" ");
                if (!line.startsWith("\t")) {
                    cls = p[0];
                    clsOffToObf.put(p[0], p[1]);
                } else if (p.length == 3) {
                    methOffToObf.computeIfAbsent(cls, k -> new HashMap<>()).put(p[0] + " " + p[1], p[2]);
                } else if (p.length == 2) {
                    fieldOffToObf.computeIfAbsent(cls, k -> new HashMap<>()).put(p[0], p[1]);
                }
            }
        }
        // 2) obf -> srg
        Map<String, Map<String, String>> methObfToSrg = new HashMap<>(); // obfClass -> "obfName obfDesc" -> srg
        Map<String, Map<String, String>> fieldObfToSrg = new HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(a[1]), StandardCharsets.UTF_8))) {
            String line, cls = null;
            r.readLine();
            while ((line = r.readLine()) != null) {
                if (line.startsWith("\t\t")) continue;
                String[] p = line.trim().split(" ");
                if (!line.startsWith("\t")) cls = p[0];
                else if (p.length == 4) methObfToSrg.computeIfAbsent(cls, k -> new HashMap<>()).put(p[0] + " " + p[1], p[2]);
                else if (p.length == 3) fieldObfToSrg.computeIfAbsent(cls, k -> new HashMap<>()).put(p[0], p[1]);
            }
        }
        // 3) composition : srg -> official (classes et descripteurs officiels)
        Pattern clsRef = Pattern.compile("L([^;]+);");
        int md = 0, fd = 0;
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(a[2]), StandardCharsets.UTF_8))) {
            for (var ce : methOffToObf.entrySet()) {
                String off = ce.getKey(), obf = clsOffToObf.get(off);
                Map<String, String> srgMap = methObfToSrg.getOrDefault(obf, Map.of());
                for (var me : ce.getValue().entrySet()) {
                    String[] nd = me.getKey().split(" ");
                    Matcher m = clsRef.matcher(nd[1]);
                    StringBuilder obfDesc = new StringBuilder();
                    while (m.find()) m.appendReplacement(obfDesc, Matcher.quoteReplacement("L" + clsOffToObf.getOrDefault(m.group(1), m.group(1)) + ";"));
                    m.appendTail(obfDesc);
                    String srg = srgMap.get(me.getValue() + " " + obfDesc);
                    if (srg == null || srg.equals(nd[0]) || !srg.startsWith("m_")) continue;
                    w.println("MD: " + off + "/" + srg + " " + nd[1] + " " + off + "/" + nd[0] + " " + nd[1]);
                    md++;
                }
            }
            for (var ce : fieldOffToObf.entrySet()) {
                String off = ce.getKey(), obf = clsOffToObf.get(off);
                Map<String, String> srgMap = fieldObfToSrg.getOrDefault(obf, Map.of());
                for (var fe : ce.getValue().entrySet()) {
                    String srg = srgMap.get(fe.getValue());
                    if (srg == null || !srg.startsWith("f_")) continue;
                    w.println("FD: " + off + "/" + srg + " " + off + "/" + fe.getKey());
                    fd++;
                }
            }
        }
        System.out.println("MD=" + md + " FD=" + fd);
    }
}
