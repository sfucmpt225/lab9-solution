/*
 * Marker: the automatic marker for "Assignment: Hashing and Hash Tables" (ADS101).
 *
 * 40 test cases x 1 mark = 40 marks: hash 6, put 10, get 5, containsKey 4,
 * remove 7, loadFactor 3 and resize 5. Only results are marked: there are no
 * marks for style or comments. The test cases are in the TEST CASES section
 * below and match the Marking table in the students' README.md.
 *
 * Needs a JDK (not just a JRE), version 11 or newer. Use the newest JDK you
 * have (17 or 21), so that a student who used newer Java syntax still compiles.
 *
 *     javac Marker.java
 *     java Marker student1-submission.zip     mark one submission and print its report
 *     java Marker submissions/                mark every .zip file in a folder
 *     java Marker a.zip b.zip c.zip           mark several submissions
 *
 * With more than one submission, the marker prints one line per submission and
 * writes marking-results/grades.csv plus one report per submission in
 * marking-results/reports/ (ready to send back to students).
 *
 * A submission can also be a .java file or an unzipped folder, which is handy
 * for checking the marker itself:   java Marker solution/HashTable.java
 *
 * What the marker does on its own:
 *   - Finds HashTable.java anywhere in the zip (a subfolder is fine, and the
 *     "__MACOSX" copies made by macOS are skipped). Only that file is compiled
 *     and marked.
 *   - A submission that does not compile scores 0; the report lists the errors.
 *   - It builds every test table itself, by creating the Node objects and
 *     writing the buckets and size fields directly, so a bug in one method
 *     cannot spoil the tests of another. Each key goes into the bucket that the
 *     student's own hash() gives (or, if that hash() throws or gives an index
 *     outside the table, the bucket that the README's hash function gives), so
 *     a wrong hash() costs marks in hash() only.
 *   - After put, remove and resize, it reads buckets and size and checks the
 *     whole table: the number of buckets, size, every key and value, and that
 *     each key is in its own bucket (the one hash() gives). The order of the
 *     nodes in a chain is not marked. get, containsKey and loadFactor must
 *     leave the table exactly as it was.
 *   - A test case earns its mark only if every check in it is right.
 *   - If a method throws an exception that the README does not allow (anything
 *     but IllegalArgumentException from put(null, value)), or calls System.exit,
 *     in any of its test cases, it scores 0 for all of them. An exception that
 *     another of the seven methods causes does not count against the tested
 *     method: one that another method throws while the tested method is calling
 *     it (for example, resize() during put()), and an
 *     ArrayIndexOutOfBoundsException that comes from hash() giving an index
 *     outside the table (the marker asks the student's hash() about the keys of
 *     each call). Then that test case scores 0, and the other method is marked
 *     by its own test cases. This does not apply to put(null, value): there,
 *     any exception but an IllegalArgumentException counts against put().
 *   - A test case that runs for more than TIME_LIMIT_MS (5 seconds) scores 0.
 *   - The tests run in a separate JVM, so neither System.exit nor an infinite
 *     loop in a submission can stop the marker.
 *   - A package line is ignored, and anything the student's code prints is hidden.
 *   - Rule 4 forbids the Java library's maps and sets (HashMap, Hashtable,
 *     HashSet, ...) and hashCode(). The marker does not take marks off for them
 *     (it marks results only), but it notes any use in the report and in
 *     grades.csv, so that you can check by hand.
 */

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

public class Marker {

    // ======================================================================
    //  Settings
    // ======================================================================

    /** The class that students submit, and the file it must be in. */
    static final String CLASS_NAME = "HashTable";
    static final String FILE_NAME = CLASS_NAME + ".java";

    /** Each test case must finish within this many milliseconds. */
    static final long TIME_LIMIT_MS = 5000;

    /** Where the results go when several submissions are marked at once. */
    static final Path RESULTS_DIR = Paths.get("marking-results");

    /** From the README: after adding a new key, put() resizes when size > MAX_LOAD_FACTOR * (number of buckets). */
    static final double MAX_LOAD_FACTOR = 0.75;

    // ======================================================================
    //  The seven methods that students write
    // ======================================================================

    enum Spec {
        HASH("hash", "hash(String, int)", "public static int hash(String key, int capacity)", true, String.class, int.class),
        PUT("put", "put(String, int)", "public void put(String key, int value)", false, String.class, int.class),
        GET("get", "get(String)", "public Integer get(String key)", false, String.class),
        CONTAINS_KEY("containsKey", "containsKey(String)", "public boolean containsKey(String key)", false, String.class),
        REMOVE("remove", "remove(String)", "public Integer remove(String key)", false, String.class),
        LOAD_FACTOR("loadFactor", "loadFactor()", "public double loadFactor()", false),
        RESIZE("resize", "resize()", "public void resize()", false);

        final String javaName;     // the method's name in HashTable.java, and its column in grades.csv
        final String title;        // the name used in the report
        final String header;       // the method header, as written in the README
        final boolean isStatic;
        final Class<?>[] params;

        Spec(String javaName, String title, String header, boolean isStatic, Class<?>... params) {
            this.javaName = javaName;
            this.title = title;
            this.header = header;
            this.isStatic = isStatic;
            this.params = params;
        }
    }

    // ======================================================================
    //  TEST CASES: 40 of them, 1 mark each, in the order of the README's
    //  Marking table (if you change a description here, change it there too).
    //  A test case earns its mark only if EVERY check in it is right.
    //
    //  A table is written as its number of buckets, then its keys and values:
    //  table(8, "cat", 3, "dog", 7) has 8 buckets and holds "cat"=3 and
    //  "dog"=7. The marker builds it by putting each key at the END of the
    //  chain in its bucket, in the order listed, so the first key listed for a
    //  bucket is the first node of that chain. The expected answers are not
    //  written here: the marker works them out with its own reference code
    //  (class Ref and class Model, near the end of this file), which follows
    //  the README.
    // ======================================================================

    static final Model EMPTY_8 = table(8);
    static final Model EMPTY_13 = table(13);

    /** The README's example table: bucket 2 holds bee; bucket 4, dog then owl; bucket 6, cat then pig. */
    static final Model README_TABLE = table(8, "cat", 3, "dog", 7, "bee", 5, "owl", 1, "pig", 9);

    /** A chain of four in bucket 6 (cat, pig, ape, ram, in that order), and dog alone in bucket 4. */
    static final Model CHAIN = table(8, "cat", 1, "pig", 2, "ape", 3, "ram", 4, "dog", 5);

    /** A chain of three in bucket 6 (cat, pig, ape), dog alone in bucket 4 and bee alone in bucket 2. */
    static final Model THREE_CHAIN = table(8, "cat", 1, "pig", 2, "ape", 3, "dog", 4, "bee", 5);

    /** 13 buckets: owl in bucket 7, cat in 8, dog in 12. A method that assumes 8 buckets fails here. */
    static final Model THIRTEEN = table(13, "cat", 30, "dog", 70, "owl", 10);

    /** Unusual values: the smallest and the largest int, zero and a negative number. */
    static final Model ODD_VALUES = table(8, "cat", Integer.MIN_VALUE, "dog", 0, "bee", -5, "emu", Integer.MAX_VALUE);

    /** Six keys in 8 buckets, one per bucket: one more new key makes put() resize. */
    static final Model SIX = table(8, "cat", 1, "dog", 2, "bee", 3, "emu", 4, "ant", 5, "cod", 6);

    /** Seven keys in 8 buckets: the table as it is when put() calls resize(). */
    static final Model SEVEN = table(8, "cat", 1, "dog", 2, "bee", 3, "emu", 4, "ant", 5, "cod", 6, "hen", 7);

    /** 40 different keys, for tables that only need some keys. */
    static final String[] WORDS = {"cat", "dog", "bee", "owl", "pig", "emu", "ant", "gnu", "yak", "hen",
            "cod", "eel", "elk", "fox", "koi", "rat", "bat", "cow", "ape", "jay",
            "ram", "lion", "wolf", "bear", "deer", "duck", "frog", "goat", "hawk", "lamb",
            "mole", "seal", "swan", "toad", "wasp", "crab", "crow", "dove", "fish", "lynx"};

    static final List<TestCase> TESTS = buildTests();
    static final int TOTAL_MARKS = TESTS.size();

    static List<TestCase> buildTests() {
        List<TestCase> t = new ArrayList<>();

        add(t, Spec.HASH, "the empty key and one-character keys",
                hashes("", 8, "a", 8, "a", 100, "Z", 7, "z", 1000, "", 1, "7", 10));
        add(t, Spec.HASH, "short keys in 8 buckets",
                hashes("cat", 8, "dog", 8, "bee", 8, "owl", 8, "pig", 8, "emu", 8, "ant", 8, "gnu", 8, "yak", 8, "hen", 8, "cod", 8,
                        "ox", 8, "lion", 8, "wolf", 8));
        add(t, Spec.HASH, "other numbers of buckets, including prime numbers and 1",
                hashes("cat", 13, "dog", 13, "cat", 101, "cat", 1, "cat", 2, "cat", 31, "zebra", 7, "zebra", 1000,
                        "hippo", 97, "mouse", 65536));
        add(t, Spec.HASH, "keys with capital letters, digits, spaces and punctuation",
                hashes("Hello, World!", 1000, "CMPT 225", 100, "Cat", 1000, "cat", 1000, "A1 b2-C3!", 1009,
                        "hash table", 64, "  ", 5, "{key: value}", 9973));
        add(t, Spec.HASH, "long keys (% must be taken at every step)",
                hashes("the quick brown fox jumps over the lazy dog", 1_000_000, "z".repeat(60), 999_983,
                        "abcdefghijklmnopqrstuvwxyz", 65_536, "Separate chaining keeps a linked list in every bucket.", 4093,
                        "0123456789".repeat(5), 1000));
        add(t, Spec.HASH, "200 random keys and numbers of buckets", randomHashes(301, 200));

        add(t, Spec.PUT, "into an empty table (8 and 13 buckets)",
                all(put(EMPTY_8, "cat", 3), put(EMPTY_13, "dog", 7)));
        add(t, Spec.PUT, "several keys in different buckets (one of them is the empty string \"\")",
                put(EMPTY_8, "cat", 3, "dog", 7, "bee", 5, "", 0, "ant", -2));
        add(t, Spec.PUT, "keys that collide share one chain",
                put(EMPTY_8, "cat", 1, "pig", 2, "ape", 3, "dog", 4, "owl", 5, "eel", 6));
        add(t, Spec.PUT, "an existing key: its value is replaced, and size does not change",
                all(put(CHAIN, "cat", 10, "ape", 30, "ram", 40, "dog", 50), put(EMPTY_8, "cat", 1, "cat", 2, "cat", -3)));
        add(t, Spec.PUT, "an existing key given as an equal, but different, String object (equals, not ==)",
                all(putFresh(CHAIN, "pig", 20, "ram", 40), putFresh(README_TABLE, "owl", 11)));
        add(t, Spec.PUT, "put(null, value) throws an IllegalArgumentException and changes nothing",
                all(putNull(EMPTY_8), putNull(README_TABLE)));
        add(t, Spec.PUT, "no resize while size is at most 0.75 times the number of buckets",
                all(put(EMPTY_8, "cat", 1, "dog", 2, "bee", 3, "emu", 4, "ant", 5, "cod", 6),
                        put(table(4, "cat", 1, "dog", 2), "bee", 3)));
        add(t, Spec.PUT, "a new key that takes size above 0.75 times the number of buckets doubles it",
                all(putResizing(SIX, "hen", 7), putResizing(table(1), "cat", 1),
                        putResizing(table(4, "cat", 1, "dog", 2, "bee", 3), "owl", 4)));
        add(t, Spec.PUT, "replacing a value never resizes the table",
                all(put(SIX, "cat", 60, "cod", 10, "ant", 70), put(table(4, "cat", 1, "dog", 2, "bee", 3), "dog", 20)));
        add(t, Spec.PUT, "100 different keys into an empty table, which grows from 8 to 256 buckets", putMany(100));

        add(t, Spec.GET, "keys alone in their buckets, and missing keys whose buckets are empty (8 and 13 buckets)",
                all(lookups(Spec.GET, README_TABLE, false, "bee", "ant", "emu"),
                        lookups(Spec.GET, THIRTEEN, false, "cat", "dog", "owl", "bee"),
                        lookups(Spec.GET, ODD_VALUES, false, "cat", "dog", "bee", "emu")));
        add(t, Spec.GET, "keys in a chain: the first, a middle and the last node",
                all(lookups(Spec.GET, CHAIN, false, "cat", "pig", "ape", "ram"),
                        lookups(Spec.GET, README_TABLE, false, "dog", "owl", "cat", "pig")));
        add(t, Spec.GET, "missing keys whose buckets hold other keys",
                lookups(Spec.GET, CHAIN, false, "gnu", "toad", "owl", "dog"));
        add(t, Spec.GET, "keys that differ only in case or by one character, and an empty table",
                all(lookups(Spec.GET, README_TABLE, false, "Cat", "ca", "cats", "cat", "PIG", "pig"),
                        lookups(Spec.GET, EMPTY_8, false, "cat", "")));
        add(t, Spec.GET, "an equal, but different, String object (equals, not ==)",
                lookups(Spec.GET, CHAIN, true, "ape", "cat", "ram", "gnu"));

        add(t, Spec.CONTAINS_KEY, "keys alone in their buckets, and missing keys whose buckets are empty (8 and 13 buckets)",
                all(lookups(Spec.CONTAINS_KEY, README_TABLE, false, "bee", "ant", "emu"),
                        lookups(Spec.CONTAINS_KEY, THIRTEEN, false, "cat", "dog", "bee")));
        add(t, Spec.CONTAINS_KEY, "keys in a chain, and missing keys whose buckets hold other keys",
                all(lookups(Spec.CONTAINS_KEY, CHAIN, false, "cat", "ape", "ram", "gnu", "owl"),
                        lookups(Spec.CONTAINS_KEY, README_TABLE, false, "owl", "pig", "toad")));
        add(t, Spec.CONTAINS_KEY, "keys that differ only in case or by one character, and an empty table",
                all(lookups(Spec.CONTAINS_KEY, README_TABLE, false, "Cat", "cat", "ca", "cats"),
                        lookups(Spec.CONTAINS_KEY, EMPTY_8, false, "cat", "")));
        add(t, Spec.CONTAINS_KEY, "an equal, but different, String object (equals, not ==)",
                lookups(Spec.CONTAINS_KEY, CHAIN, true, "pig", "ram", "gnu"));

        add(t, Spec.REMOVE, "a key that is alone in its bucket",
                all(remove(THREE_CHAIN, "dog"), remove(THREE_CHAIN, "bee"), remove(THIRTEEN, "cat")));
        add(t, Spec.REMOVE, "the first node of a chain",
                all(remove(THREE_CHAIN, "cat"), remove(README_TABLE, "dog")));
        add(t, Spec.REMOVE, "a middle node of a chain",
                all(remove(THREE_CHAIN, "pig"), remove(CHAIN, "ape")));
        add(t, Spec.REMOVE, "the last node of a chain",
                all(remove(THREE_CHAIN, "ape"), remove(README_TABLE, "pig")));
        add(t, Spec.REMOVE, "missing keys return null and change nothing",
                all(remove(THREE_CHAIN, "ant"), remove(THREE_CHAIN, "gnu"), remove(THREE_CHAIN, "Cat"), remove(EMPTY_8, "cat")));
        add(t, Spec.REMOVE, "removing every key, one at a time, until the table is empty",
                all(removeInTurn(THREE_CHAIN, false, "pig", "dog", "cat", "bee", "ape"),
                        removeInTurn(CHAIN, false, "ram", "cat", "ape", "pig", "dog")));
        add(t, Spec.REMOVE, "removing the same key twice, and an equal, but different, String object",
                all(removeInTurn(THREE_CHAIN, false, "ape", "ape"), removeInTurn(CHAIN, true, "pig", "cat")));

        add(t, Spec.LOAD_FACTOR, "an empty table, and tables with one key",
                loadFactors(0, 8, 1, 8, 1, 1, 0, 13));
        add(t, Spec.LOAD_FACTOR, "a few keys (the answer is not a whole number)",
                loadFactors(3, 8, 6, 8, 1, 3, 2, 3, 5, 10));
        add(t, Spec.LOAD_FACTOR, "more keys than buckets (a load factor above 1)",
                loadFactors(5, 2, 12, 4, 7, 3));

        add(t, Spec.RESIZE, "an empty table: the number of buckets doubles",
                all(resize(EMPTY_8, 1), resize(table(1), 1), resize(EMPTY_13, 1)));
        add(t, Spec.RESIZE, "keys alone in their buckets move to their buckets in the new table",
                all(resize(table(8, "cat", 3, "dog", 7, "bee", 5), 1), resize(THIRTEEN, 1)));
        add(t, Spec.RESIZE, "a chain whose keys go to different buckets in the new table",
                all(resize(table(8, "cat", 1, "pig", 2, "ape", 3, "ram", 4, "dog", 5, "owl", 6), 1), resize(README_TABLE, 1)));
        add(t, Spec.RESIZE, "resizing twice in a row",
                resize(table(4, "cat", 1, "pig", 2, "dog", 3, "bee", 4), 2));
        add(t, Spec.RESIZE, "larger tables (7 keys in 8 buckets, and 24 keys in 32 buckets)",
                all(resize(SEVEN, 1), resize(words(32, 24), 1)));

        return Collections.unmodifiableList(t);
    }

    static void add(List<TestCase> tests, Spec spec, String description, List<Check> checks) {
        int number = 1;
        for (TestCase other : tests) {
            if (other.spec == spec) number++;
        }
        tests.add(new TestCase(tests.size(), spec, number, description, checks));
    }

    @SafeVarargs
    static List<Check> all(List<Check>... groups) {
        List<Check> checks = new ArrayList<>();
        for (List<Check> g : groups) checks.addAll(g);
        return checks;
    }

    static List<TestCase> testsOf(Spec spec) {
        List<TestCase> result = new ArrayList<>();
        for (TestCase t : TESTS) {
            if (t.spec == spec) result.add(t);
        }
        return result;
    }

    // ----------------------------------------------------------------------
    //  The kinds of check. Each returns null if it passes, or a description
    //  of what went wrong. An exception from the student's code arrives as a
    //  StudentException, and counts as unexpected unless a check catches it.
    // ----------------------------------------------------------------------

    /** hash(key, capacity) for each pair: a key, then a number of buckets. */
    static List<Check> hashes(Object... keysAndCapacities) {
        List<Check> checks = new ArrayList<>();
        for (int i = 0; i < keysAndCapacities.length; i += 2) {
            String key = (String) keysAndCapacities[i];
            int capacity = (Integer) keysAndCapacities[i + 1];
            int expected = Ref.hash(key, capacity);
            checks.add(new Check("hash(" + quote(key) + ", " + capacity + ")", false, s -> {
                Object answer = s.call(Spec.HASH, null, key, capacity);
                if (sameInt(expected, answer)) return null;
                String range = answer instanceof Integer && ((Integer) answer < 0 || (Integer) answer >= capacity)
                        ? " (a bucket index must be from 0 to " + (capacity - 1) + ")" : "";
                return "expected " + expected + ", got " + show(answer) + range;
            }));
        }
        return checks;
    }

    /** n random keys (0 to 50 printable characters) with random numbers of buckets (1 to 1,000,000). */
    static List<Check> randomHashes(long seed, int n) {
        Random random = new Random(seed);
        Object[] pairs = new Object[2 * n];
        for (int i = 0; i < n; i++) {
            int length = random.nextInt(51);
            StringBuilder key = new StringBuilder();
            for (int j = 0; j < length; j++) key.append((char) (32 + random.nextInt(95)));
            pairs[2 * i] = key.toString();
            pairs[2 * i + 1] = random.nextInt(4) == 0 ? 1 + random.nextInt(20) : 1 + random.nextInt(1_000_000);
        }
        return hashes(pairs);
    }

    /** The puts, one after another, into a table that starts as start; checks the whole table after each one. */
    static List<Check> put(Model start, Object... keysAndValues) {
        return List.of(putCheck(putsText(keysAndValues, false) + " into " + tableText(start), start, keysAndValues, false, true));
    }

    /** Like put, but each key is passed as a new String object, equal to the key in the table but not the same object. */
    static List<Check> putFresh(Model start, Object... keysAndValues) {
        return List.of(putCheck(putsText(keysAndValues, true) + " into " + tableText(start), start, keysAndValues, true, true));
    }

    /**
     * Like put, for a put() that resizes the table. It does not check which bucket each key is in, so that a
     * resize() that puts keys in the wrong buckets costs marks in resize() only.
     */
    static List<Check> putResizing(Model start, Object... keysAndValues) {
        return List.of(putCheck(putsText(keysAndValues, false) + " into " + tableText(start), start, keysAndValues, false, false));
    }

    /** n new keys into an empty table with 8 buckets, and a new value for an earlier key after every tenth one. */
    static List<Check> putMany(int n) {
        List<Object> steps = new ArrayList<>();
        String[] keys = new String[n];
        for (int i = 0; i < n; i++) {
            keys[i] = "key" + i;
            steps.add(keys[i]);
            steps.add(7 * i - 50);
            if (i % 10 == 9) {
                steps.add(keys[i - 4]);
                steps.add(-i);
            }
        }
        String call = "put(\"key0\", -50), put(\"key1\", -43), ..., put(\"key99\", 643): " + n + " new keys, and "
                + (n / 10) + " new values for keys already there, into " + tableText(EMPTY_8);
        return List.of(putCheck(call, EMPTY_8, steps.toArray(), false, true));
    }

    static Check putCheck(String call, Model start, Object[] steps, boolean fresh, boolean placement) {
        int count = steps.length / 2;
        return new Check(call, false, s -> {
            Object table = s.newTable(start);
            Model expected = start;
            for (int k = 0; k < count; k++) {
                String key = (String) steps[2 * k];
                int value = (Integer) steps[2 * k + 1];
                expected = expected.put(key, value);
                String what = "put(" + quoteArg(key, fresh) + ", " + value + ")";
                String which = count == 1 ? "" : " (the " + ordinal(k + 1) + " put)";
                try {
                    s.beforeCall(table, key, true);
                    s.call(Spec.PUT, table, fresh ? new String(key) : key, value);
                } catch (StudentException e) {
                    throw count == 1 ? e : e.during(what + which);
                }
                String problem = Ref.compare(expected, s.read(table), s, placement);
                if (problem != null) {
                    if (fresh && problem.contains(" times (each key")) {
                        problem += " (the key was an equal, but different, String object: compare keys with equals, not ==)";
                    }
                    return "after " + what + which + ", " + problem;
                }
            }
            return null;
        });
    }

    /** put(null, 1) must throw an IllegalArgumentException and leave the table as it was. */
    static List<Check> putNull(Model start) {
        return List.of(new Check("put(null, 1) into " + tableText(start), true, s -> {
            Object table = s.newTable(start);
            Snapshot before = s.read(table);
            try {
                s.call(Spec.PUT, table, null, 1);
            } catch (StudentException e) {
                if (!(e.thrown instanceof IllegalArgumentException)) throw e;
                String change = change(before, s.read(table));
                return change == null ? null : "threw an IllegalArgumentException (right), but first it " + change;
            }
            String change = change(before, s.read(table));
            return "expected an IllegalArgumentException, but it returned normally" + (change == null ? "" : ", and it " + change);
        }));
    }

    /** get(key) or containsKey(key) for each key, each on a new copy of the table, which must not change. */
    static List<Check> lookups(Spec spec, Model m, boolean fresh, String... keys) {
        List<Check> checks = new ArrayList<>();
        for (String key : keys) {
            Object expected = spec == Spec.GET ? m.entries.get(key) : Boolean.valueOf(m.entries.containsKey(key));
            String call = spec.javaName + "(" + quoteArg(key, fresh) + ") on " + tableText(m);
            checks.add(new Check(call, false, s -> {
                Object table = s.newTable(m);
                Snapshot before = s.read(table);
                s.beforeCall(table, key, false);
                Object answer = s.call(spec, table, fresh ? new String(key) : key);
                boolean right = spec == Spec.GET ? sameInteger((Integer) expected, answer) : expected.equals(answer);
                if (!right) {
                    String why = "";
                    boolean found = m.entries.containsKey(key);
                    if (found && fresh && (answer == null || Boolean.FALSE.equals(answer))) {
                        why = " (the key was an equal, but different, String object: compare keys with equals, not ==)";
                    } else if (found && m.capacity != 8 && (answer == null || Boolean.FALSE.equals(answer))) {
                        why = " (this table has " + m.capacity + " buckets: find the bucket with hash(key, buckets.length))";
                    } else if (!found && expected == null) {
                        why = " (the key is not in the table)";
                    }
                    return "expected " + show(expected) + ", got " + show(answer) + why;
                }
                String change = change(before, s.read(table));
                return change == null ? null
                        : "returned " + show(answer) + " (right), but it " + change + " (" + spec.javaName + "() must not change the table)";
            }));
        }
        return checks;
    }

    /** remove(key) on a new copy of the table, for each key. */
    static List<Check> remove(Model m, String... keys) {
        List<Check> checks = new ArrayList<>();
        for (String key : keys) {
            checks.add(removeCheck("remove(" + quote(key) + ") on " + tableText(m), m, new String[]{key}, false));
        }
        return checks;
    }

    /** The removes, one after another, on one table. */
    static List<Check> removeInTurn(Model m, boolean fresh, String... keys) {
        List<String> calls = new ArrayList<>();
        for (String key : keys) calls.add("remove(" + quoteArg(key, fresh) + ")");
        return List.of(removeCheck(String.join(", ", calls) + " on " + tableText(m), m, keys, fresh));
    }

    static Check removeCheck(String call, Model start, String[] keys, boolean fresh) {
        return new Check(call, false, s -> {
            Object table = s.newTable(start);
            Model expected = start;
            for (int k = 0; k < keys.length; k++) {
                String key = keys[k];
                Integer answer = expected.entries.get(key);
                expected = expected.remove(key);
                String what = "remove(" + quoteArg(key, fresh) + ")";
                String which = keys.length == 1 ? "" : " (the " + ordinal(k + 1) + " remove)";
                Object result;
                try {
                    s.beforeCall(table, key, false);
                    result = s.call(Spec.REMOVE, table, fresh ? new String(key) : key);
                } catch (StudentException e) {
                    throw keys.length == 1 ? e : e.during(what + which);
                }
                String it = keys.length == 1 ? "" : what + which + " ";
                if (!sameInteger(answer, result)) {
                    String why = answer == null ? " (the key is not in the table)"
                            : fresh && result == null ? " (the key was an equal, but different, String object: compare keys with equals, not ==)" : "";
                    return it + "returned " + show(result) + ", expected " + show(answer) + why;
                }
                String problem = Ref.compare(expected, s.read(table), s, true);
                if (problem != null) {
                    return it + "returned " + show(result) + " (right), but then " + problem;
                }
            }
            return null;
        });
    }

    /** loadFactor() for each pair: a number of keys, then a number of buckets. */
    static List<Check> loadFactors(int... keysAndCapacities) {
        List<Check> checks = new ArrayList<>();
        for (int i = 0; i < keysAndCapacities.length; i += 2) {
            int n = keysAndCapacities[i];
            int capacity = keysAndCapacities[i + 1];
            Model m = words(capacity, n);
            double expected = (double) n / capacity;
            String call = "loadFactor() on a table with " + n + (n == 1 ? " key" : " keys") + " in " + capacity
                    + (capacity == 1 ? " bucket" : " buckets");
            checks.add(new Check(call, false, s -> {
                Object table = s.newTable(m);
                Snapshot before = s.read(table);
                Object answer = s.call(Spec.LOAD_FACTOR, table);
                if (!(answer instanceof Number) || Math.abs(((Number) answer).doubleValue() - expected) > 1e-9) {
                    String why = answer instanceof Number && ((Number) answer).doubleValue() == n / capacity
                            ? " (integer division? In Java, " + n + " / " + capacity + " is " + (n / capacity) + ": make one of them a double first)" : "";
                    return "expected " + expected + ", got " + show(answer) + why;
                }
                String change = change(before, s.read(table));
                return change == null ? null : "returned " + expected + " (right), but it " + change + " (loadFactor() must not change the table)";
            }));
        }
        return checks;
    }

    /** resize() the given number of times on one table; checks the whole table after each one. */
    static List<Check> resize(Model m, int times) {
        String call = (times == 1 ? "resize()" : "resize(), " + times + " times,") + " on " + tableText(m);
        return List.of(new Check(call, false, s -> {
            Object table = s.newTable(m);
            Model expected = m;
            for (int k = 1; k <= times; k++) {
                expected = expected.resized();
                try {
                    s.beforeCall(table, null, true);
                    s.call(Spec.RESIZE, table);
                } catch (StudentException e) {
                    throw times == 1 ? e : e.during("the " + ordinal(k) + " resize()");
                }
                String problem = Ref.compare(expected, s.read(table), s, true);
                if (problem != null) return (times == 1 ? "afterwards, " : "after the " + ordinal(k) + " resize(), ") + problem;
            }
            return null;
        }));
    }

    /** A table with the given number of buckets, holding the keys and values listed (a key, then its value). */
    static Model table(int capacity, Object... keysAndValues) {
        LinkedHashMap<String, Integer> entries = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            String key = (String) keysAndValues[i];
            if (entries.put(key, (Integer) keysAndValues[i + 1]) != null) {
                throw new IllegalArgumentException("the key " + key + " is listed twice");   // a mistake in the tests
            }
        }
        return new Model(capacity, entries);
    }

    /** A table with the given number of buckets that holds the first n WORDS, with the values 1 to n. */
    static Model words(int capacity, int n) {
        Object[] keysAndValues = new Object[2 * n];
        for (int i = 0; i < n; i++) {
            keysAndValues[2 * i] = WORDS[i];
            keysAndValues[2 * i + 1] = i + 1;
        }
        return table(capacity, keysAndValues);
    }

    /** What changed between two readings of a table, e.g. "changed size from 3 to 2", or null if nothing did. */
    static String change(Snapshot before, Snapshot after) {
        if (after.sameAs(before)) return null;
        if (after.capacity != before.capacity) {
            return "changed the number of buckets from " + before.capacity + " to " + after.capacity;
        }
        if (after.chains.equals(before.chains)) return "changed size from " + before.size + " to " + after.size;
        return "changed the table from " + before.text() + " to " + after.text();
    }

    // ======================================================================
    //  Main
    // ======================================================================

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals(WORKER_FLAG)) {
            workerMain(args);           // internal: this is the separate JVM that runs the tests
            return;
        }
        if (args.length == 0 || args[0].startsWith("-")) {
            printUsage();
            System.exit(args.length == 0 ? 1 : 0);
        }
        List<Path> submissions = new ArrayList<>();
        for (String arg : args) {
            Path p = Paths.get(arg);
            if (!Files.exists(p)) {
                System.err.println("Not found: " + arg);
                System.exit(1);
            }
            List<Path> zips = Files.isDirectory(p) ? zipsIn(p) : Collections.<Path>emptyList();
            if (zips.isEmpty()) {
                submissions.add(p);     // a zip, a .java file, or an unzipped submission folder
            } else {
                submissions.addAll(zips);
            }
        }
        if (ToolProvider.getSystemJavaCompiler() == null) {
            System.err.println("No Java compiler found. Run the marker with a JDK (version 11 or newer), not a JRE.");
            System.exit(1);
        }
        checkWorkerJvm();
        if (submissions.size() == 1) {
            for (String line : mark(submissions.get(0)).report) System.out.println(line);
        } else {
            markMany(submissions);
        }
    }

    static void printUsage() {
        System.out.println("Usage:");
        System.out.println("  java Marker student1-submission.zip   mark one submission and print its report");
        System.out.println("  java Marker submissions/              mark every .zip file in a folder");
        System.out.println("  java Marker a.zip b.zip ...           mark several submissions");
        System.out.println();
        System.out.println("A submission can also be a " + FILE_NAME + " file or an unzipped folder.");
        System.out.println("With several submissions, the results go to " + RESULTS_DIR + File.separator
                + " (grades.csv, and one report per submission).");
    }

    /** The .zip files directly inside a folder, in alphabetical order. */
    static List<Path> zipsIn(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(f -> Files.isRegularFile(f) && f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"))
                    .sorted(Comparator.comparing(Path::toString))
                    .collect(Collectors.toList());
        }
    }

    /** Marks several submissions: one line each on the screen, plus grades.csv and a report per submission. */
    static void markMany(List<Path> submissions) throws IOException {
        Path reportDir = RESULTS_DIR.resolve("reports");
        Files.createDirectories(reportDir);
        Path csvFile = RESULTS_DIR.resolve("grades.csv");
        System.out.println("Marking " + submissions.size() + " submissions ...");
        int sum = 0;
        Set<String> usedIds = new HashSet<>();
        try (BufferedWriter csv = Files.newBufferedWriter(csvFile, StandardCharsets.UTF_8)) {
            List<String> header = new ArrayList<>(List.of("submission"));
            for (Spec spec : Spec.values()) header.add(spec.javaName);
            header.addAll(List.of("total", "out_of", "percent", "notes"));
            csv.write(String.join(",", header));
            csv.newLine();

            for (Path submission : submissions) {
                Result r = mark(submission);
                String id = r.id;
                for (int n = 2; !usedIds.add(id); n++) id = r.id + "-" + n;   // two submissions with the same name
                Files.write(reportDir.resolve(safeFileName(id) + ".txt"), r.report, StandardCharsets.UTF_8);
                sum += r.total();

                List<String> row = new ArrayList<>(List.of(id));
                for (Spec spec : Spec.values()) row.add(String.valueOf(r.marks.getOrDefault(spec, 0)));
                row.add(String.valueOf(r.total()));
                row.add(String.valueOf(TOTAL_MARKS));
                row.add(String.format(Locale.ROOT, "%.1f", 100.0 * r.total() / TOTAL_MARKS));
                row.add(String.join("; ", r.notes));
                csv.write(row.stream().map(Marker::csvField).collect(Collectors.joining(",")));
                csv.newLine();
                csv.flush();

                System.out.println(String.format("  %-40s %2d / %d%s", id, r.total(), TOTAL_MARKS,
                        r.notes.isEmpty() ? "" : "   " + String.join("; ", r.notes)));
            }
        }
        System.out.println();
        System.out.println(String.format(Locale.ROOT, "Done. Average: %.1f / %d", (double) sum / submissions.size(), TOTAL_MARKS));
        System.out.println("Grades:  " + csvFile);
        System.out.println("Reports: " + reportDir + File.separator);
    }

    // ======================================================================
    //  Marking one submission
    // ======================================================================

    /** Marks one submission. Never throws: every problem ends up in the report. */
    static Result mark(Path submission) {
        Result r = new Result(submissionId(submission));
        r.report.add("Assignment: Hashing and Hash Tables - marking report");
        r.report.add("Submission:  " + submission);
        Path workDir = null;
        try {
            Found found = findSource(submission);
            r.report.add("Marked file: " + found.where);
            for (String note : found.notes) {
                r.report.add("Note:        " + note);
                r.notes.add(note);
            }

            workDir = Files.createTempDirectory("marker-");
            Path classDir = Files.createDirectory(workDir.resolve("classes"));
            String source = decode(found.bytes);
            Compiled compiled = compile(source, classDir);
            if (!compiled.errors.isEmpty()) {
                r.report.add("Compiles:    NO, so the submission scores 0.");
                r.report.add("");
                r.report.add("Compiler errors:");
                for (String error : compiled.errors) r.report.add("    " + error);
                if (!compiled.classNames.isEmpty() && !compiled.classNames.contains(CLASS_NAME)) {
                    r.report.add("    (The class must be named " + CLASS_NAME + "; this file declares "
                            + String.join(", ", compiled.classNames) + ".)");
                }
                r.notes.add("does not compile");
                return finish(r);
            }
            if (!compiled.packageName.isEmpty()) {
                r.report.add("Note:        the line \"package " + compiled.packageName + ";\" was ignored");
                r.notes.add("package line ignored");
            }
            Path classFile = classDir.resolve(compiled.className.replace('.', File.separatorChar) + ".class");
            if (!Files.isRegularFile(classFile)) {
                r.report.add("Compiles:    yes, but there is no class named " + CLASS_NAME
                        + (compiled.classNames.isEmpty() ? "" : " (found: " + String.join(", ", compiled.classNames) + ")")
                        + ", so the submission scores 0.");
                r.notes.add("no class named " + CLASS_NAME);
                return finish(r);
            }
            r.report.add("Compiles:    yes");
            for (String use : libraryUses(source)) {
                r.report.add("Note:        it uses " + use + ", which rule 4 of the README does not allow.");
                r.report.add("             No marks were taken off for this (only results are marked): check by hand.");
                r.notes.add("uses " + use + " (rule 4: check by hand)");
            }
            r.report.add("");

            RunResult run = runTests(workDir, classDir, compiled.className);
            if (run.setupProblem != null) {
                r.report.add("The marker could not test this submission: " + run.setupProblem);
                r.report.add("Every test case scores 0.");
                r.report.add("");
                r.notes.add("could not be tested: " + run.setupProblem);
                for (Spec spec : Spec.values()) r.marks.put(spec, 0);
                addSummary(r, Collections.<Spec, String>emptyMap());
            } else {
                addResults(r, run.outcomes);
            }
        } catch (Problem p) {
            r.report.add(p.getMessage());
            r.notes.add(p.note);
        } catch (Throwable e) {
            r.report.add("");
            r.report.add("MARKER ERROR: the marker could not finish this submission (" + e + ").");
            r.report.add("This is not the student's fault: mark this submission by hand.");
            r.notes.add("MARKER ERROR, mark by hand: " + oneLine(e.toString()));
        } finally {
            deleteQuietly(workDir);
        }
        return finish(r);
    }

    /** The report shows at most this many problems per test case. */
    static final int MAX_DETAILS = 3;

    /** The per-method part of the report: every test case, what went wrong, and the marks. */
    static void addResults(Result r, Map<Integer, TestOutcome> outcomes) {
        Map<Spec, String> crashes = new EnumMap<>(Spec.class);
        List<String> exited = new ArrayList<>();
        Map<String, List<String>> threw = new LinkedHashMap<>();   // exception -> the methods that threw it
        Set<String> untestable = new LinkedHashSet<>();
        for (Spec spec : Spec.values()) {
            List<TestCase> tests = testsOf(spec);
            int passed = 0;
            String crash = null;
            Set<String> timedOut = new LinkedHashSet<>();
            boolean missing = false;
            boolean markerError = false;
            for (TestCase t : tests) {
                TestOutcome o = outcomes.get(t.index);
                if (o.passed()) passed++;
                if (crash == null) crash = o.crashName;
                if (o.timedOut) timedOut.add(String.valueOf(t.number));
                missing |= o.missing;
                markerError |= o.markerError;
                untestable.addAll(o.untestable);
            }
            int marks = crash == null ? passed : 0;
            r.marks.put(spec, marks);

            r.report.add(padRight(spec.title, 60) + marks + " / " + tests.size());
            Set<String> said = new HashSet<>();   // a "cannot be tested" problem once is enough
            for (TestCase t : tests) {
                TestOutcome o = outcomes.get(t.index);
                r.report.add(String.format("  %2d  %-7s  %s", t.number, o.status(), t.description));
                List<String> details = new ArrayList<>();
                for (String d : o.details()) {
                    if (!(o.missing || !o.untestable.isEmpty()) || said.add(d)) details.add(d);
                }
                for (int i = 0; i < details.size() && i < MAX_DETAILS; i++) {
                    r.report.add("               " + shorten(details.get(i), 600));
                }
                if (details.size() > MAX_DETAILS) {
                    int more = details.size() - MAX_DETAILS;
                    r.report.add("               ... and " + more + " more " + (more == 1 ? "problem" : "problems") + " in this test case");
                }
            }
            if (crash != null) {
                r.report.add("      => " + spec.title + (crash.equals(EXIT) ? " stopped the test JVM (System.exit?)"
                        : " threw an unexpected exception (" + crash + ")")
                        + ", so it scores 0 for all " + tests.size() + " of its test cases.");
                crashes.put(spec, crash);
                if (crash.equals(EXIT)) exited.add(spec.javaName);
                else threw.computeIfAbsent(crash, k -> new ArrayList<>()).add(spec.javaName);
            }
            if (missing) r.notes.add(spec.javaName + " not found");
            if (!timedOut.isEmpty()) r.notes.add(spec.javaName + " ran out of time (test " + String.join(", ", timedOut) + ")");
            if (markerError) r.notes.add("MARKER ERROR in " + spec.javaName + ", check by hand");
            r.report.add("");
        }
        for (Map.Entry<String, List<String>> e : threw.entrySet()) {
            r.notes.add("unexpected " + e.getKey() + " in " + String.join(", ", e.getValue()));
        }
        if (!exited.isEmpty()) r.notes.add("System.exit in " + String.join(", ", exited));
        for (String u : untestable) r.notes.add("could not set up test tables: " + u);
        addSummary(r, crashes);
    }

    static void addSummary(Result r, Map<Spec, String> crashes) {
        r.report.add("Summary");
        for (Spec spec : Spec.values()) {
            int tests = testsOf(spec).size();
            String crash = crashes.get(spec);
            String why = crash == null ? "" : crash.equals(EXIT) ? "   stopped the test JVM (System.exit?)"
                    : "   unexpected exception (" + crash + ")";
            r.report.add(String.format("  %-22s %2d / %d%s", spec.title, r.marks.getOrDefault(spec, 0), tests, why));
        }
    }

    static Result finish(Result r) {
        r.report.add("");
        r.report.add(String.format(Locale.ROOT, "FINAL GRADE: %d / %d (%.1f%%)",
                r.total(), TOTAL_MARKS, 100.0 * r.total() / TOTAL_MARKS));
        return r;
    }

    /** "student1-submission" for student1-submission.zip; the file or folder name otherwise. */
    static String submissionId(Path submission) {
        Path name = submission.toAbsolutePath().normalize().getFileName();
        String s = name == null ? submission.toString() : name.toString();
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".zip")) return s.substring(0, s.length() - 4);
        return s;
    }

    // ======================================================================
    //  Rule 4: library code that does the work for the student
    // ======================================================================

    static final String[][] FORBIDDEN = {
            {"\\bHashMap\\b", "HashMap"},
            {"\\bHashtable\\b", "Hashtable"},
            {"\\bHashSet\\b", "HashSet"},
            {"\\bLinkedHashMap\\b", "LinkedHashMap"},
            {"\\bLinkedHashSet\\b", "LinkedHashSet"},
            {"\\bTreeMap\\b", "TreeMap"},
            {"\\bTreeSet\\b", "TreeSet"},
            {"\\b(Concurrent|Identity|Weak)HashMap\\b", "another HashMap class"},
            {"\\b(Map|Set)\\s*\\.\\s*(of|ofEntries|copyOf)\\s*\\(", "Map.of or Set.of"},
            {"\\.\\s*hashCode\\s*\\(", "hashCode()"},
            {"\\bObjects\\s*\\.\\s*hash\\s*\\(", "Objects.hash()"},
    };

    /** What the source uses that rule 4 forbids, e.g. "HashMap (line 140)". Comments and strings do not count. */
    static List<String> libraryUses(String source) {
        String code = codeOnly(source);
        List<String> uses = new ArrayList<>();
        for (String[] f : FORBIDDEN) {
            Matcher m = Pattern.compile(f[0]).matcher(code);
            if (m.find()) {
                int line = 1;
                for (int i = 0; i < m.start(); i++) if (code.charAt(i) == '\n') line++;
                uses.add(f[1] + " (line " + line + ")");   // the first use of each kind is enough
            }
        }
        return uses;
    }

    /** The source with comments, strings and char literals blanked out (line breaks are kept). */
    static String codeOnly(String src) {
        StringBuilder b = new StringBuilder(src.length());
        int i = 0;
        int n = src.length();
        while (i < n) {
            char c = src.charAt(i);
            if (c == '/' && i + 1 < n && src.charAt(i + 1) == '/') {
                while (i < n && src.charAt(i) != '\n') {
                    b.append(' ');
                    i++;
                }
            } else if (c == '/' && i + 1 < n && src.charAt(i + 1) == '*') {
                b.append("  ");
                i += 2;
                while (i < n && !(src.charAt(i) == '*' && i + 1 < n && src.charAt(i + 1) == '/')) {
                    b.append(src.charAt(i) == '\n' ? '\n' : ' ');
                    i++;
                }
                if (i < n) {
                    b.append("  ");
                    i += 2;
                }
            } else if (c == '"' || c == '\'') {
                b.append(' ');
                i++;
                while (i < n && src.charAt(i) != c && src.charAt(i) != '\n') {
                    if (src.charAt(i) == '\\' && i + 1 < n) {
                        b.append(' ');
                        i++;
                    }
                    b.append(' ');
                    i++;
                }
                if (i < n && src.charAt(i) == c) {
                    b.append(' ');
                    i++;
                }
            } else {
                b.append(c);
                i++;
            }
        }
        return b.toString();
    }

    // ======================================================================
    //  Finding HashTable.java in a submission
    // ======================================================================

    static final Pattern DECLARES_CLASS = Pattern.compile("\\bclass\\s+" + CLASS_NAME + "\\b");
    static final int MAX_SOURCE_BYTES = 2_000_000;

    static Found findSource(Path submission) throws IOException, Problem {
        if (Files.isDirectory(submission)) return findInFolder(submission);
        String name = submission.getFileName().toString();
        if (name.toLowerCase(Locale.ROOT).endsWith(".java")) {
            Found f = new Found(slashes(submission), Files.readAllBytes(submission));
            if (!name.equals(FILE_NAME)) f.notes.add("the file is named " + name + "; it was marked as " + FILE_NAME);
            return f;
        }
        return findInZip(submission);   // anything else should be a zip file
    }

    static Found findInZip(Path zip) throws IOException, Problem {
        IOException firstError = null;
        for (Charset names : List.of(StandardCharsets.UTF_8, StandardCharsets.ISO_8859_1)) {   // file names in a zip: UTF-8, or an older encoding
            Map<String, byte[]> javaFiles = new TreeMap<>();
            List<String> allFiles = new ArrayList<>();
            try (ZipFile zf = new ZipFile(zip.toFile(), names)) {
                Enumeration<? extends ZipEntry> entries = zf.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    if (e.isDirectory() || isJunk(e.getName())) continue;
                    allFiles.add(e.getName());
                    if (e.getName().toLowerCase(Locale.ROOT).endsWith(".java")) {
                        try (InputStream in = zf.getInputStream(e)) {
                            javaFiles.put(e.getName(), readAtMost(in, MAX_SOURCE_BYTES));
                        }
                    }
                }
            } catch (ZipException | IllegalArgumentException e) {
                if (firstError == null) firstError = e instanceof IOException ? (IOException) e : new IOException(e.getMessage(), e);
                continue;
            }
            return choose(javaFiles, allFiles, " (in the zip)");
        }
        String why = firstError.getMessage() != null ? firstError.getMessage() : firstError.toString();
        throw new Problem("The submission could not be opened as a zip file (" + why + "), so it scores 0.",
                "not a readable zip file");
    }

    static Found findInFolder(Path folder) throws IOException, Problem {
        Map<String, byte[]> javaFiles = new TreeMap<>();
        List<String> allFiles = new ArrayList<>();
        List<Path> paths;
        try (Stream<Path> walk = Files.walk(folder)) {
            paths = walk.filter(Files::isRegularFile).sorted().collect(Collectors.toList());
        }
        for (Path p : paths) {
            String relative = slashes(folder.relativize(p));
            if (isJunk(relative)) continue;
            allFiles.add(relative);
            if (relative.toLowerCase(Locale.ROOT).endsWith(".java")) {
                try (InputStream in = Files.newInputStream(p)) {
                    javaFiles.put(relative, readAtMost(in, MAX_SOURCE_BYTES));
                }
            }
        }
        return choose(javaFiles, allFiles, " (in " + slashes(folder) + ")");
    }

    /**
     * Picks the file to mark: one named HashTable.java; failing that, one named like it in another case;
     * failing that, a .java file that declares class HashTable. The least deeply nested one wins.
     */
    static Found choose(Map<String, byte[]> javaFiles, List<String> allFiles, String where) throws Problem {
        List<String> group = new ArrayList<>();
        String reason = null;
        for (String path : javaFiles.keySet()) {
            if (baseName(path).equals(FILE_NAME)) group.add(path);
        }
        if (group.isEmpty()) {
            for (String path : javaFiles.keySet()) {
                if (baseName(path).equalsIgnoreCase(FILE_NAME)) group.add(path);
            }
            reason = "its name is " + FILE_NAME + " in a different case";
        }
        if (group.isEmpty()) {
            for (Map.Entry<String, byte[]> e : javaFiles.entrySet()) {
                if (DECLARES_CLASS.matcher(decode(e.getValue())).find()) group.add(e.getKey());
            }
            reason = "it declares class " + CLASS_NAME;
        }
        if (group.isEmpty()) {
            String contents = allFiles.isEmpty() ? "nothing" : String.join(", ", allFiles.subList(0, Math.min(15, allFiles.size())))
                    + (allFiles.size() > 15 ? ", ... (" + allFiles.size() + " files)" : "");
            throw new Problem("No " + FILE_NAME + " was found in the submission, so it scores 0.\n"
                    + "The submission contains: " + contents, "no " + FILE_NAME + " found");
        }
        group.sort(Comparator.comparingInt((String p) -> p.split("/").length).thenComparing(Comparator.<String>naturalOrder()));
        String chosen = group.get(0);
        Found f = new Found(chosen + where, javaFiles.get(chosen));
        if (!baseName(chosen).equals(FILE_NAME)) {
            f.notes.add("there is no file named " + FILE_NAME + "; marked " + chosen + " because " + reason);
        }
        if (group.size() > 1) {
            f.notes.add(group.size() + " candidate files (" + String.join(", ", group) + "); marked " + chosen);
        }
        return f;
    }

    /** Files that are not part of the submission: macOS zip leftovers. */
    static boolean isJunk(String path) {
        for (String part : path.split("/")) {
            if (part.equals("__MACOSX") || part.startsWith("._") || part.equals(".DS_Store")) return true;
        }
        return false;
    }

    static String baseName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    static byte[] readAtMost(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) > 0 && out.size() < max) out.write(buffer, 0, n);
        return out.toByteArray();
    }

    /** The source text. Drops the byte-order mark that some Windows editors add, and reads UTF-16 files too. */
    static String decode(byte[] bytes) {
        if (bytes.length >= 2 && ((bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xFE) || (bytes[0] == (byte) 0xFE && bytes[1] == (byte) 0xFF))) {
            return new String(bytes, StandardCharsets.UTF_16);
        }
        String s = new String(bytes, StandardCharsets.UTF_8);
        return s.startsWith("\uFEFF") ? s.substring(1) : s;
    }

    // ======================================================================
    //  Compiling (in memory, whatever the file was called)
    // ======================================================================

    static Compiled compile(String source, Path classDir) throws IOException {
        Compiled result = new Compiled();
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        JavaFileObject unit = new SimpleJavaFileObject(URI.create("string:///" + FILE_NAME), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return source;
            }
        };
        try (StandardJavaFileManager files = javac.getStandardFileManager(diagnostics, Locale.ENGLISH, StandardCharsets.UTF_8)) {
            files.setLocation(StandardLocation.CLASS_OUTPUT, List.of(classDir.toFile()));
            files.setLocation(StandardLocation.CLASS_PATH, List.of(classDir.toFile()));   // see nothing else on the disk
            JavacTask task = (JavacTask) javac.getTask(null, files, diagnostics,
                    List.of("-g", "-proc:none", "-nowarn", "-Xlint:none"), null, List.of(unit));
            try {
                for (CompilationUnitTree u : task.parse()) {
                    if (u.getPackageName() != null) result.packageName = u.getPackageName().toString();
                    for (Tree type : u.getTypeDecls()) {
                        if (type instanceof ClassTree) result.classNames.add(((ClassTree) type).getSimpleName().toString());
                    }
                }
                result.className = result.packageName.isEmpty() ? CLASS_NAME : result.packageName + "." + CLASS_NAME;
                task.generate();
            } catch (RuntimeException | Error e) {
                result.errors.add("the compiler failed: " + oneLine(e.toString()));
            }
        }
        int errorCount = 0;
        for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
            if (d.getKind() != Diagnostic.Kind.ERROR) continue;
            errorCount++;
            if (errorCount <= 10) {
                String where = d.getLineNumber() > 0 ? "line " + d.getLineNumber() + ": " : "";
                result.errors.add(where + oneLine(d.getMessage(Locale.ENGLISH)).replaceAll(" {2,}", " "));
            }
        }
        if (errorCount > 10) result.errors.add("... and " + (errorCount - 10) + " more errors");
        return result;
    }

    // ======================================================================
    //  Running the tests in a separate JVM (the marker's side)
    // ======================================================================

    static final String WORKER_FLAG = "--run-tests";   // internal: starts a test JVM
    static final String TAG = "@@marker@@ ";           // marks the test JVM's messages to the marker
    static final String EXIT = "System.exit";          // the "exception" recorded when the test JVM stops

    /** Makes sure that a test JVM can start, so that a set-up problem shows up once, not once per student. */
    static void checkWorkerJvm() {
        Path workDir = null;
        try {
            workDir = Files.createTempDirectory("marker-");
            JvmRun run = startWorker(workDir, List.of("--ping"), 60_000);
            if (run.lines.contains("READY")) return;
            System.err.println("Could not start a separate JVM to run the tests." + (run.errors.isEmpty() ? "" : " It said: " + run.errors));
        } catch (Exception e) {
            System.err.println("Could not start a separate JVM to run the tests: " + (e.getMessage() != null ? e.getMessage() : e));
        } finally {
            deleteQuietly(workDir);
        }
        System.err.println("Compile the marker with  javac Marker.java  and run it with  java Marker ...");
        System.exit(1);
    }

    /**
     * Runs every test case in a test JVM. If the test JVM stops part-way (System.exit) or a test case
     * runs out of time (an infinite loop), a new test JVM carries on with the test cases that are left.
     */
    static RunResult runTests(Path workDir, Path classDir, String className) throws Exception {
        RunResult result = new RunResult();
        List<Integer> todo = new ArrayList<>();
        for (TestCase t : TESTS) {
            result.outcomes.put(t.index, new TestOutcome());
            todo.add(t.index);
        }
        while (!todo.isEmpty()) {
            String testList = todo.stream().map(String::valueOf).collect(Collectors.joining(","));
            long timeLimit = 30_000 + todo.size() * (TIME_LIMIT_MS + 1_000);
            JvmRun run = startWorker(workDir, List.of(classDir.toString(), className, testList), timeLimit);

            boolean ready = false;
            Set<Integer> started = new HashSet<>();
            Map<Integer, String> lastCall = new HashMap<>();   // test case -> the call it was running most recently
            for (String line : run.lines) {
                String kind = firstWord(line);
                String rest = afterFirstWord(line);
                try {
                    if (kind.equals("READY")) {
                        ready = true;
                    } else if (kind.equals("SETUP")) {
                        result.setupProblem = rest;
                    } else if (kind.equals("START")) {
                        started.add(Integer.parseInt(rest));
                    } else if (kind.equals("RUNNING")) {
                        lastCall.put(Integer.parseInt(firstWord(rest)), afterFirstWord(rest));
                    } else if (kind.equals("DETAIL")) {
                        result.outcomes.get(Integer.parseInt(firstWord(rest))).add(afterFirstWord(rest));
                    } else if (kind.equals("END")) {
                        result.outcomes.get(Integer.parseInt(rest)).ended = true;
                    }
                } catch (RuntimeException e) {
                    // not one of our lines; ignore it
                }
            }
            if (result.setupProblem != null) return result;
            if (!ready) {
                throw new IllegalStateException("the test JVM did not start"
                        + (run.errors.isEmpty() ? "" : ": " + shorten(run.errors, 300)));
            }
            List<Integer> left = new ArrayList<>();
            Integer stopped = null;   // the test case that was running when the test JVM stopped
            for (int i : todo) {
                if (result.outcomes.get(i).ended) continue;
                if (stopped == null && started.contains(i)) {
                    stopped = i;
                } else {
                    left.add(i);
                }
            }
            if (stopped != null) {
                TestOutcome o = result.outcomes.get(stopped);
                String call = lastCall.containsKey(stopped) ? lastCall.get(stopped) + ": " : "";
                if (run.finished) {
                    o.crash(EXIT, call + "the test JVM stopped during this call (does the code call System.exit?)");
                } else {
                    o.timeOut(call + "did not finish within the time limit (an infinite loop?)");
                }
                o.ended = true;
            } else if (left.size() == todo.size()) {   // no progress at all: give up rather than loop forever
                throw new IllegalStateException("the test JVM stopped without finishing a test case"
                        + (run.errors.isEmpty() ? "" : ": " + shorten(run.errors, 300)));
            }
            todo = left;
        }
        return result;
    }

    /** Starts a test JVM with the given arguments and waits (at most timeLimitMs) for it to finish. */
    static JvmRun startWorker(Path workDir, List<String> args, long timeLimitMs) throws Exception {
        List<String> command = workerCommand();
        command.addAll(args);
        Path out = workDir.resolve("test-jvm-output.txt");
        Path err = workDir.resolve("test-jvm-errors.txt");
        Process process = new ProcessBuilder(command)
                .directory(workDir.toFile())       // files that the student's code writes land in the temporary folder
                .redirectOutput(out.toFile())
                .redirectError(err.toFile())
                .start();
        JvmRun run = new JvmRun();
        run.finished = process.waitFor(timeLimitMs, TimeUnit.MILLISECONDS);
        if (!run.finished) {
            process.destroyForcibly();
            process.waitFor();
        }
        for (String line : readLines(out)) {
            if (line.startsWith(TAG)) run.lines.add(line.substring(TAG.length()));
        }
        run.errors = readLines(err).stream()
                .filter(line -> !line.startsWith("Picked up "))   // JAVA_TOOL_OPTIONS notices
                .collect(Collectors.joining(" ")).trim();
        return run;
    }

    /** The command that starts a new JVM running this marker in test mode. */
    static List<String> workerCommand() throws Exception {
        String java = Paths.get(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java").toString();
        List<String> command = new ArrayList<>(List.of(java, "-Xmx256m"));
        CodeSource code = Marker.class.getProtectionDomain().getCodeSource();
        if (code == null || code.getLocation() == null) {   // e.g. "java Marker.java" on JDK 11
            throw new IllegalStateException("cannot tell where the marker's class files are");
        }
        Path self = Paths.get(code.getLocation().toURI());
        if (self.toString().endsWith(".java")) {
            command.add(self.toString());                // the marker was started as: java Marker.java
        } else {
            command.add("-cp");
            command.add(self.toString());                // the folder (or jar) that holds Marker.class
            command.add(Marker.class.getName());
        }
        command.add(WORKER_FLAG);
        return command;
    }

    // ======================================================================
    //  The test JVM
    // ======================================================================

    /** Each test case runs in its own thread with a large stack, so deep (but finite) recursion is fine. */
    static final long TEST_STACK_BYTES = 64L * 1024 * 1024;

    /** The test JVM: loads the student's class, runs the test cases and reports every result to the marker. */
    static void workerMain(String[] args) throws Exception {
        PrintStream toMarker = new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8");
        if (args.length == 2 && args[1].equals("--ping")) {
            toMarker.println(TAG + "READY");
            Runtime.getRuntime().halt(0);
        }
        Path classDir = Paths.get(args[1]);
        String className = args[2];
        List<Integer> tests = new ArrayList<>();
        for (String s : args[3].split(",")) tests.add(Integer.parseInt(s));

        // Hide anything the student's code prints, and give it an empty System.in.
        PrintStream nowhere = new PrintStream(OutputStream.nullOutputStream());
        System.setOut(nowhere);
        System.setErr(nowhere);
        System.setIn(new ByteArrayInputStream(new byte[0]));

        Emitter out = new Emitter(toMarker);
        Student loaded;
        try {
            loaded = new Student(classDir, className);
        } catch (Throwable e) {
            out.line("SETUP could not load the class " + className + " (" + e + ")");
            Runtime.getRuntime().halt(0);
            return;
        }
        Student student = loaded;
        out.line("READY");

        for (int i : tests) {
            TestCase t = TESTS.get(i);
            out.line("START " + i);
            Thread thread = new Thread(null, () -> runTestCase(student, t, out), "test-" + i, TEST_STACK_BYTES);
            thread.setDaemon(true);
            thread.start();
            thread.join(TIME_LIMIT_MS);
            if (thread.isAlive()) {
                String call = out.lastCall(i);
                out.detail(i, "TIMEOUT", (call == null ? "" : call + ": ") + "did not finish within "
                        + seconds(TIME_LIMIT_MS) + " (an infinite loop?)");
                out.line("END " + i);
                Runtime.getRuntime().halt(0);   // the marker starts a new test JVM for the test cases that are left
            }
            out.line("END " + i);
        }
        out.line("DONE");
        Runtime.getRuntime().halt(0);   // stop now, even if the student's code started threads of its own
    }

    /** Runs every check of one test case, reporting each one that goes wrong. */
    static void runTestCase(Student s, TestCase t, Emitter out) {
        String missing = s.missing.get(t.spec);
        if (missing != null) {
            out.detail(t.index, "MISSING", missing);
            return;
        }
        for (Check c : t.checks) {
            out.running(t.index, c.call);
            s.hashTrouble = null;
            try {
                String problem = c.body.run(s);
                if (problem != null) out.detail(t.index, "FAIL", c.call + ": " + problem);
            } catch (StudentException e) {
                Throwable thrown = e.thrown instanceof ExceptionInInitializerError && e.thrown.getCause() != null
                        ? e.thrown.getCause() : e.thrown;
                String badIndex = !c.nullKey && t.spec != Spec.HASH && thrown instanceof ArrayIndexOutOfBoundsException
                        ? s.hashTrouble : null;
                Spec origin = c.nullKey ? null : originOf(thrown, s.classNames, t.spec);
                if (badIndex != null) {   // hash() gave an index outside the table: it counts against hash()
                    out.detail(t.index, "FAIL", c.call + ": " + t.spec.javaName + "() " + describe(thrown, s.classNames)
                            + e.context + ", because " + badIndex + ". This counts against hash(), not "
                            + t.spec.javaName + "().");
                } else if (origin != null) {   // another of the seven methods threw it: it does not count against this one
                    out.detail(t.index, "FAIL", c.call + ": " + origin.javaName + "() " + describe(thrown, s.classNames)
                            + e.context + ", while " + t.spec.javaName + "() was calling it. This counts against "
                            + origin.javaName + "(), not " + t.spec.javaName + "().");
                } else {
                    out.detail(t.index, "CRASH", simpleName(thrown) + " " + c.call + ": "
                            + describe(thrown, s.classNames) + e.context + hint(t.spec, c, thrown));
                }
            } catch (CannotTest e) {
                out.detail(t.index, "UNTESTABLE", e.getMessage());
                return;   // the other checks cannot be set up either
            } catch (BrokenTable e) {
                out.detail(t.index, "FAIL", c.call + ": afterwards the table is broken: " + e.getMessage());
            } catch (VirtualMachineError e) {   // e.g. OutOfMemoryError just after the student's code ran
                out.detail(t.index, "CRASH", simpleName(e) + " " + c.call + ": threw " + simpleName(e));
            } catch (Throwable e) {
                out.detail(t.index, "ERROR", c.call + ": the marker could not run this check (" + e + ")");
            }
        }
    }

    /**
     * The method among the seven that threw the exception first: the innermost of them in the stack trace.
     * Returns null if that is the tested method itself (or if none of the seven is in the stack trace), and
     * for errors such as StackOverflowError, which always count against the tested method.
     */
    static Spec originOf(Throwable thrown, Set<String> studentClasses, Spec tested) {
        if (thrown instanceof VirtualMachineError) return null;
        for (StackTraceElement frame : thrown.getStackTrace()) {
            if (!studentClasses.contains(frame.getClassName())) continue;
            for (Spec spec : Spec.values()) {
                if (spec.javaName.equals(frame.getMethodName())) return spec == tested ? null : spec;
            }
        }
        return null;
    }

    /** A hint added to the report when the student's code throws, for the most common causes. */
    static String hint(Spec spec, Check c, Throwable thrown) {
        if (c.nullKey) {
            return " (put(null, value) must throw an IllegalArgumentException)";
        }
        if (spec == Spec.PUT && thrown instanceof IllegalArgumentException) {
            return " (an IllegalArgumentException is allowed only when the key is null; any other String, even \"\", is a valid key)";
        }
        if (thrown instanceof ArrayIndexOutOfBoundsException && spec != Spec.HASH) {
            return " (a bucket index must be from 0 to buckets.length - 1: find it with hash(key, buckets.length))";
        }
        if (thrown instanceof NullPointerException && spec != Spec.HASH && spec != Spec.LOAD_FACTOR) {
            return " (a bucket can be empty, and the last node of a chain has next == null: check for null before you use a node)";
        }
        return "";
    }

    /** One line about an exception from the student's code: its type, the line it came from, and its message. */
    static String describe(Throwable e, Set<String> studentClasses) {
        if (e instanceof ExceptionInInitializerError && e.getCause() != null) e = e.getCause();
        StringBuilder s = new StringBuilder("threw ").append(simpleName(e));
        for (StackTraceElement frame : e.getStackTrace()) {
            if (studentClasses.contains(frame.getClassName()) && frame.getLineNumber() > 0) {
                s.append(" at line ").append(frame.getLineNumber()).append(" (in ").append(frame.getMethodName()).append(")");
                break;
            }
        }
        if (e instanceof StackOverflowError) {
            s.append(": infinite recursion? (for example, put() and resize() calling each other forever)");
        } else {
            String message;
            try {
                message = e.getMessage();
            } catch (Throwable ignored) {
                message = null;
            }
            if (message != null) s.append(": ").append(shorten(oneLine(message), 200));
        }
        return s.toString();
    }

    static String simpleName(Throwable e) {
        String name = e.getClass().getSimpleName();
        return name.isEmpty() ? e.getClass().getName() : name;
    }

    // ======================================================================
    //  The student's class, seen through reflection
    // ======================================================================

    static final String RULE_1 = "(Rule 1 in the README: the provided code must not be changed.)";

    /** A table holding more nodes than this is broken (a chain that loops was caught earlier). */
    static final int MAX_NODES = 100_000;

    static final class Student {
        final Class<?> tableClass;
        final Set<String> classNames;                                  // the student's classes (for stack traces)
        final Class<?> nodeClass;                                      // HashTable.Node, or null
        final Field buckets;                                           // the fields: null if they cannot be used
        final Field size;
        final Field nodeKey;
        final Field nodeValue;
        final Field nodeNext;
        final Constructor<?> nodeConstructor;                          // Node(String, int, Node), or null
        final Constructor<?> emptyConstructor;                         // HashTable(), or null
        final String fieldProblem;                                     // why test tables cannot be built, or null
        final Map<Spec, Method> members = new EnumMap<>(Spec.class);
        final Map<Spec, String> missing = new EnumMap<>(Spec.class);   // why a method cannot be called
        final Map<String, Integer> placements = new HashMap<>();       // "capacity:key" -> the key's bucket
        final Map<String, String> hashTroubles = new HashMap<>();      // "capacity:key" -> what the student's hash() did wrong

        /**
         * What the student's hash() did wrong (gave an index outside the table, or threw) for a key of the call
         * that is running now, or null. Set by placement(); beforeCall() clears it before each call.
         */
        String hashTrouble;

        Student(Path classDir, String className) throws Exception {
            classNames = classNamesIn(classDir);
            // The parent is the platform class loader, so no other HashTable.class on the disk can get in the way.
            URLClassLoader loader = new URLClassLoader(new URL[]{classDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
            tableClass = Class.forName(className, false, loader);

            List<String> problems = new ArrayList<>();
            Class<?> node = null;
            try {
                node = Class.forName(className + "$Node", false, loader);
            } catch (ClassNotFoundException | LinkageError e) {
                problems.add("there is no class Node inside " + CLASS_NAME);
            }
            nodeClass = node;
            buckets = node == null ? null : field(tableClass, "buckets", Array.newInstance(node, 0).getClass(), problems);
            size = field(tableClass, "size", int.class, problems);
            nodeKey = node == null ? null : field(node, "key", String.class, problems);
            nodeValue = node == null ? null : field(node, "value", int.class, problems);
            nodeNext = node == null ? null : field(node, "next", node, problems);
            Constructor<?> nc = null;
            if (node != null) {
                try {
                    nc = node.getDeclaredConstructor(String.class, int.class, node);
                    nc.setAccessible(true);
                } catch (NoSuchMethodException | LinkageError e) {
                    problems.add("the class Node has no constructor Node(String key, int value, Node next)");
                }
            }
            nodeConstructor = nc;
            Constructor<?> empty = null;
            try {
                empty = tableClass.getDeclaredConstructor();
                empty.setAccessible(true);
            } catch (NoSuchMethodException | LinkageError e) {
                problems.add(CLASS_NAME + " has no constructor without parameters");
            }
            emptyConstructor = empty;
            fieldProblem = problems.isEmpty() ? null : String.join("; ", problems) + ". " + RULE_1;

            for (Spec spec : Spec.values()) {
                try {
                    Method m = tableClass.getDeclaredMethod(spec.javaName, spec.params);
                    m.setAccessible(true);
                    if (spec.isStatic && !Modifier.isStatic(m.getModifiers()) && emptyConstructor == null) {
                        missing.put(spec, spec.title + " should be static; it should be: " + spec.header);
                        continue;
                    }
                    members.put(spec, m);
                } catch (NoSuchMethodException | LinkageError e) {
                    missing.put(spec, "method not found; it should be: " + spec.header + similarMethods(tableClass, spec));
                }
            }
        }

        static Field field(Class<?> owner, String name, Class<?> type, List<String> problems) {
            String where = owner.getSimpleName().equals("Node") ? "the class Node" : CLASS_NAME;
            try {
                Field f = owner.getDeclaredField(name);
                if (f.getType() != type) {
                    problems.add("the field " + name + " in " + where + " should have the type " + type.getSimpleName()
                            + ", but it has the type " + f.getType().getSimpleName());
                    return null;
                }
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException | LinkageError e) {
                problems.add("there is no field named " + name + " in " + where);
                return null;
            }
        }

        /**
         * A new table with the given number of buckets that holds exactly the model's keys and values, made
         * with the provided HashTable() constructor. Each key goes at the end of the chain in its bucket (see
         * placement), in the model's order.
         */
        Object newTable(Model m) throws StudentException, CannotTest {
            if (fieldProblem != null) throw new CannotTest(fieldProblem);
            Object table = create(emptyConstructor, " (in the provided HashTable(), while the marker was creating a test table)");
            Object array = Array.newInstance(nodeClass, m.capacity);
            Object[] last = new Object[m.capacity];   // the last node of each chain so far
            for (Map.Entry<String, Integer> e : m.entries.entrySet()) {
                int b = placement(e.getKey(), m.capacity);
                Object node;
                try {
                    node = nodeConstructor.newInstance(e.getKey(), e.getValue(), null);
                } catch (ReflectiveOperationException | LinkageError x) {
                    throw new CannotTest("the provided Node constructor failed (" + x + "). " + RULE_1);
                }
                if (last[b] == null) {
                    Array.set(array, b, node);
                } else {
                    set(nodeNext, last[b], node);
                }
                last[b] = node;
            }
            set(buckets, table, array);
            set(size, table, m.size());
            return table;
        }

        /**
         * The bucket where the marker puts key, in its test tables and when it checks results: the bucket that
         * the student's own hash(key, capacity) gives, so that a wrong hash() costs marks in hash() only. If
         * hash() cannot be called, throws, or gives an index outside the table, the README's hash function.
         */
        int placement(String key, int capacity) {
            String memo = capacity + ":" + key;
            Integer known = placements.get(memo);
            if (known == null) {
                int bucket = Ref.hash(key, capacity);
                Method h = members.get(Spec.HASH);
                if (h != null) {
                    String call = "hash(" + quote(key) + ", " + capacity + ")";
                    try {
                        Object target = Modifier.isStatic(h.getModifiers()) ? null : emptyConstructor.newInstance();
                        Object answer = h.invoke(target, key, capacity);
                        if (answer instanceof Integer && (Integer) answer >= 0 && (Integer) answer < capacity) {
                            bucket = (Integer) answer;
                        } else {
                            hashTroubles.put(memo, call + " returned " + show(answer) + ", which is not a bucket index (0 to "
                                    + (capacity - 1) + ")");
                        }
                    } catch (InvocationTargetException e) {
                        hashTroubles.put(memo, call + " threw " + simpleName(e.getCause() != null ? e.getCause() : e));
                    } catch (Throwable e) {
                        // use the README's hash function
                    }
                }
                placements.put(memo, bucket);
                known = bucket;
            }
            String trouble = hashTroubles.get(memo);
            if (trouble != null && hashTrouble == null) hashTrouble = trouble;
            return known;
        }

        /**
         * Called just before one of the student's methods (other than hash) is given key. Asks the student's
         * hash() for the bucket of key with the table's number of buckets (and, if the call may resize the
         * table, for every key with twice as many buckets), so that hashTrouble says whether a crash in the
         * call could be hash()'s fault: an ArrayIndexOutOfBoundsException because hash() gave an index outside
         * the table counts against hash(), not against the method being tested.
         */
        void beforeCall(Object table, String key, boolean mayResize) throws CannotTest, BrokenTable {
            hashTrouble = null;
            Snapshot now = read(table);
            if (key != null) placement(key, now.capacity);
            if (mayResize) {
                for (List<Entry> chain : now.chains) {
                    for (Entry e : chain) {
                        if (e.key != null) placement(e.key, 2 * now.capacity);
                    }
                }
                if (key != null) placement(key, 2 * now.capacity);
            }
        }

        /** The table as it is now: its number of buckets, its size field, and every chain. */
        Snapshot read(Object table) throws CannotTest, BrokenTable {
            if (fieldProblem != null) throw new CannotTest(fieldProblem);
            Object array = get(buckets, table);
            int n = (Integer) get(size, table);
            if (array == null) throw new BrokenTable("its buckets field is null");
            int capacity = Array.getLength(array);
            List<List<Entry>> chains = new ArrayList<>(capacity);
            Map<Object, Integer> seen = new IdentityHashMap<>();
            for (int i = 0; i < capacity; i++) {
                List<Entry> chain = new ArrayList<>();
                Object node = Array.get(array, i);
                while (node != null) {
                    Integer earlier = seen.put(node, i);
                    if (earlier != null) {
                        throw new BrokenTable(earlier == i
                                ? "the chain in bucket " + i + " loops back on itself (a node's next points to a node earlier in the chain)"
                                : "the same node is in the chains of bucket " + earlier + " and bucket " + i);
                    }
                    if (seen.size() > MAX_NODES) throw new BrokenTable("it holds more than " + MAX_NODES + " nodes");
                    chain.add(new Entry((String) get(nodeKey, node), (Integer) get(nodeValue, node)));
                    node = get(nodeNext, node);
                }
                chains.add(chain);
            }
            return new Snapshot(capacity, n, chains);
        }

        /** Calls one of the student's methods. A static method ignores the table. */
        Object call(Spec spec, Object table, Object... args) throws StudentException {
            Method m = members.get(spec);
            Object target = null;
            if (!Modifier.isStatic(m.getModifiers())) {
                target = table != null ? table : create(emptyConstructor, "");   // a static method made non-static
            }
            try {
                return m.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw new StudentException(e.getCause() != null ? e.getCause() : e, "");
            } catch (LinkageError e) {          // e.g. the class's static initializer failed
                throw new StudentException(e, "");
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        static Object create(Constructor<?> c, String context, Object... args) throws StudentException {
            try {
                return c.newInstance(args);
            } catch (InvocationTargetException e) {
                throw new StudentException(e.getCause() != null ? e.getCause() : e, context);
            } catch (LinkageError e) {
                throw new StudentException(e, context);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        static void set(Field f, Object target, Object v) {
            try {
                f.set(target, v);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        static Object get(Field f, Object target) {
            try {
                return f.get(target);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        /** The names of the classes in classDir, e.g. HashTable and HashTable$Node. */
        static Set<String> classNamesIn(Path classDir) throws IOException {
            try (Stream<Path> walk = Files.walk(classDir)) {
                return walk.filter(p -> p.toString().endsWith(".class"))
                        .map(p -> slashes(classDir.relativize(p)).replace('/', '.').replaceAll("\\.class$", ""))
                        .collect(Collectors.toSet());
            }
        }

        /** " (found: Integer get(Object))" if the class has methods with a similar name. */
        static String similarMethods(Class<?> cls, Spec spec) {
            List<String> similar = new ArrayList<>();
            try {
                for (Method m : cls.getDeclaredMethods()) {
                    if (m.getName().equalsIgnoreCase(spec.javaName)) {
                        similar.add((Modifier.isStatic(m.getModifiers()) ? "static " : "") + m.getReturnType().getSimpleName() + " "
                                + m.getName() + "(" + Arrays.stream(m.getParameterTypes()).map(Class::getSimpleName).collect(Collectors.joining(", ")) + ")");
                    }
                }
            } catch (LinkageError e) {
                // cannot list the methods; say nothing more
            }
            return similar.isEmpty() ? "" : " (found: " + String.join(", ", similar) + ")";
        }
    }

    /** What the test JVM tells the marker. Every message is one line that starts with TAG. */
    static final class Emitter {
        final PrintStream out;
        final Map<Integer, String> calls = new ConcurrentHashMap<>();

        Emitter(PrintStream out) {
            this.out = out;
        }

        void line(String text) {
            out.println(TAG + oneLine(text));
        }

        void running(int test, String call) {
            calls.put(test, call);
            line("RUNNING " + test + " " + call);
        }

        void detail(int test, String kind, String text) {
            line("DETAIL " + test + " " + kind + " " + text);
        }

        String lastCall(int test) {
            return calls.get(test);
        }
    }

    // ======================================================================
    //  The reference: the README's hash function, and tables as plain data
    // ======================================================================

    /**
     * A table as the marker expects it to be: its number of buckets, and its keys with their values. Model's
     * methods follow the README: put() adds or replaces, then resizes if size > 0.75 * capacity after adding
     * a new key; remove() removes; resized() doubles the number of buckets.
     */
    static final class Model {
        final int capacity;
        final LinkedHashMap<String, Integer> entries;

        Model(int capacity, LinkedHashMap<String, Integer> entries) {
            this.capacity = capacity;
            this.entries = entries;
        }

        int size() {
            return entries.size();
        }

        Model put(String key, int value) {
            LinkedHashMap<String, Integer> e = new LinkedHashMap<>(entries);
            boolean isNew = e.put(key, value) == null;
            int c = capacity;
            if (isNew && e.size() > MAX_LOAD_FACTOR * c) c *= 2;
            return new Model(c, e);
        }

        Model remove(String key) {
            LinkedHashMap<String, Integer> e = new LinkedHashMap<>(entries);
            e.remove(key);
            return new Model(capacity, e);
        }

        Model resized() {
            return new Model(2 * capacity, new LinkedHashMap<>(entries));
        }
    }

    /** One node of a student's table, as read through reflection. */
    static final class Entry {
        final String key;   // null if the node's key is null (a bug)
        final int value;

        Entry(String key, int value) {
            this.key = key;
            this.value = value;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Entry && Objects.equals(key, ((Entry) o).key) && value == ((Entry) o).value;
        }

        @Override
        public int hashCode() {
            return Objects.hash(key, value);
        }

        String text() {
            return quote(key) + "=" + value;
        }
    }

    /** A student's table, read at one moment: its number of buckets, its size field and its chains. */
    static final class Snapshot {
        final int capacity;
        final int size;
        final List<List<Entry>> chains;

        Snapshot(int capacity, int size, List<List<Entry>> chains) {
            this.capacity = capacity;
            this.size = size;
            this.chains = chains;
        }

        int nodes() {
            int n = 0;
            for (List<Entry> chain : chains) n += chain.size();
            return n;
        }

        boolean sameAs(Snapshot other) {
            return capacity == other.capacity && size == other.size && chains.equals(other.chains);
        }

        /** E.g. {2: ["bee"=5], 4: ["dog"=7, "owl"=1]} (8 buckets), with each chain in its real order. */
        String text() {
            if (nodes() > SHOW_KEYS) return "a table with " + nodes() + " nodes in " + bucketsText(capacity);
            TreeMap<Integer, List<String>> byBucket = new TreeMap<>();
            for (int i = 0; i < chains.size(); i++) {
                for (Entry e : chains.get(i)) byBucket.computeIfAbsent(i, b -> new ArrayList<>()).add(e.text());
            }
            return tableText(byBucket, capacity);
        }
    }

    static final class Ref {

        /** The README's hash function. */
        static int hash(String key, int capacity) {
            int h = 0;
            for (int i = 0; i < key.length(); i++) {
                h = (31 * h + key.charAt(i)) % capacity;
            }
            return h;
        }

        /**
         * null if the student's table is the expected one: the same number of buckets, the same keys with the
         * same values (each key once), size equal to the number of keys, and, if placement is true, each key in
         * the bucket that placement() gives. Otherwise, what is wrong (the first few problems).
         */
        static String compare(Model expected, Snapshot actual, Student s, boolean placement) {
            List<String> problems = new ArrayList<>();
            boolean rightCapacity = actual.capacity == expected.capacity;
            if (!rightCapacity) {
                problems.add("the table should have " + expected.capacity + " buckets, not " + actual.capacity);
            }
            Map<String, Integer> count = new LinkedHashMap<>();
            Map<String, Integer> bucketOf = new HashMap<>();
            Map<String, Integer> valueOf = new HashMap<>();
            int nullKeys = 0;
            int nullKeyBucket = -1;
            for (int i = 0; i < actual.chains.size(); i++) {
                for (Entry e : actual.chains.get(i)) {
                    if (e.key == null) {
                        if (nullKeys++ == 0) nullKeyBucket = i;
                        continue;
                    }
                    count.merge(e.key, 1, Integer::sum);
                    bucketOf.putIfAbsent(e.key, i);
                    valueOf.putIfAbsent(e.key, e.value);
                }
            }
            if (nullKeys > 0) {
                problems.add(nullKeys == 1 ? "a node in bucket " + nullKeyBucket + " has the key null" : nullKeys + " nodes have the key null");
            }
            for (Map.Entry<String, Integer> c : count.entrySet()) {
                if (c.getValue() > 1) problems.add(quote(c.getKey()) + " is in the table " + c.getValue() + " times (each key must be in it only once)");
            }
            for (Map.Entry<String, Integer> e : expected.entries.entrySet()) {
                if (!count.containsKey(e.getKey())) problems.add(quote(e.getKey()) + "=" + e.getValue() + " is missing");
            }
            for (String key : count.keySet()) {
                if (!expected.entries.containsKey(key)) {
                    problems.add("the table holds " + quote(key) + "=" + valueOf.get(key) + ", which should not be there");
                }
            }
            for (Map.Entry<String, Integer> e : expected.entries.entrySet()) {
                Integer v = valueOf.get(e.getKey());
                if (v != null && !v.equals(e.getValue())) {
                    problems.add(quote(e.getKey()) + " should have the value " + e.getValue() + ", not " + v);
                }
            }
            if (placement && rightCapacity) {
                for (String key : expected.entries.keySet()) {
                    Integer b = bucketOf.get(key);
                    if (b == null) continue;
                    int want = s.placement(key, actual.capacity);
                    if (b != want) {
                        problems.add(quote(key) + " is in bucket " + b + ", but it belongs in bucket " + want
                                + " (hash(" + quote(key) + ", " + actual.capacity + ") = " + want + ")");
                    }
                }
            }
            if (actual.size != expected.size()) problems.add("size should be " + expected.size() + ", not " + actual.size);
            if (problems.isEmpty()) return null;

            StringBuilder text = new StringBuilder(String.join("; ", problems.subList(0, Math.min(3, problems.size()))));
            if (problems.size() > 3) text.append("; and ").append(problems.size() - 3).append(" more");
            if (actual.nodes() <= SHOW_KEYS) text.append(" (the table is now ").append(actual.text()).append(")");
            return text.toString();
        }
    }

    // ======================================================================
    //  Small helpers
    // ======================================================================

    /** Tables with up to this many keys are shown in full in the report. */
    static final int SHOW_KEYS = 8;

    /**
     * A test table as the report shows it: its non-empty buckets, each with its chain, in the order the marker
     * builds it, e.g. {2: ["bee"=5], 4: ["dog"=7, "owl"=1]} (8 buckets). Buckets are worked out with the
     * README's hash function.
     */
    static String tableText(Model m) {
        if (m.size() > SHOW_KEYS) return "a table with " + m.size() + " keys in " + bucketsText(m.capacity);
        TreeMap<Integer, List<String>> byBucket = new TreeMap<>();
        for (Map.Entry<String, Integer> e : m.entries.entrySet()) {
            byBucket.computeIfAbsent(Ref.hash(e.getKey(), m.capacity), b -> new ArrayList<>()).add(quote(e.getKey()) + "=" + e.getValue());
        }
        return tableText(byBucket, m.capacity);
    }

    static String tableText(TreeMap<Integer, List<String>> byBucket, int capacity) {
        StringBuilder b = new StringBuilder("{");
        for (Map.Entry<Integer, List<String>> e : byBucket.entrySet()) {
            if (b.length() > 1) b.append(", ");
            b.append(e.getKey()).append(": [").append(String.join(", ", e.getValue())).append("]");
        }
        return b.append("} (").append(bucketsText(capacity)).append(")").toString();
    }

    static String bucketsText(int capacity) {
        return capacity + (capacity == 1 ? " bucket" : " buckets");
    }

    /** A key as Java source writes it, e.g. "cat"; long keys are shortened. null is null. */
    static String quote(String key) {
        if (key == null) return "null";
        String shown = key.length() <= 30 ? key : key.substring(0, 24);
        StringBuilder b = new StringBuilder("\"");
        for (char c : shown.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\');
            b.append(c);
        }
        b.append(key.length() <= 30 ? "\"" : "...\" (" + key.length() + " characters)");
        return b.toString();
    }

    /** A key as an argument: "pig", or new String("pig") for an equal, but different, String object. */
    static String quoteArg(String key, boolean fresh) {
        return fresh ? "new String(" + quote(key) + ")" : quote(key);
    }

    /** E.g. put("cat", 3), put("dog", 7); many puts are shortened. */
    static String putsText(Object[] steps, boolean fresh) {
        int count = steps.length / 2;
        List<String> calls = new ArrayList<>();
        for (int k = 0; k < count; k++) calls.add("put(" + quoteArg((String) steps[2 * k], fresh) + ", " + steps[2 * k + 1] + ")");
        if (count <= 6) return String.join(", ", calls);
        return calls.get(0) + ", " + calls.get(1) + ", ..., " + calls.get(count - 1) + " (" + count + " puts)";
    }

    /** "1st", "2nd", "3rd", "4th", ..., "11th", "12th", "13th", "21st", ... */
    static String ordinal(int n) {
        int lastTwo = n % 100;
        int last = n % 10;
        String suffix = lastTwo >= 11 && lastTwo <= 13 ? "th" : last == 1 ? "st" : last == 2 ? "nd" : last == 3 ? "rd" : "th";
        return n + suffix;
    }

    /** Numbers are compared by value, so a long or short result is fine too. */
    static boolean sameInt(int expected, Object actual) {
        return (actual instanceof Integer || actual instanceof Long || actual instanceof Short || actual instanceof Byte)
                && ((Number) actual).longValue() == expected;
    }

    /** get() and remove(): null must be null; a number must have the same value. */
    static boolean sameInteger(Integer expected, Object actual) {
        return expected == null ? actual == null : sameInt(expected, actual);
    }

    /** A value as the report shows it. */
    static String show(Object value) {
        if (value == null) return "null";
        String s;
        try {
            s = String.valueOf(value);
        } catch (Throwable e) {
            s = "a " + value.getClass().getSimpleName();
        }
        return shorten(oneLine(s), 300);
    }

    static List<String> readLines(Path file) {
        try {
            return Arrays.asList(new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\\R"));
        } catch (IOException e) {
            return List.of();
        }
    }

    static void deleteQuietly(Path dir) {
        if (dir == null) return;
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path p : paths.sorted(Comparator.reverseOrder()).collect(Collectors.toList())) {
                Files.deleteIfExists(p);
            }
        } catch (IOException | RuntimeException e) {
            // a leftover temporary folder does no harm
        }
    }

    static String oneLine(String s) {
        return s.replaceAll("\\s*\\R\\s*", "; ").trim();
    }

    static String shorten(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "... (" + s.length() + " characters)";
    }

    static String padRight(String s, int width) {
        StringBuilder b = new StringBuilder(s);
        while (b.length() < width) b.append(' ');
        return b.toString();
    }

    static String seconds(long ms) {
        return (ms % 1000 == 0 ? String.valueOf(ms / 1000) : String.valueOf(ms / 1000.0)) + " seconds";
    }

    static String slashes(Path p) {
        return p.toString().replace('\\', '/');
    }

    static String firstWord(String s) {
        int space = s.indexOf(' ');
        return space < 0 ? s : s.substring(0, space);
    }

    static String afterFirstWord(String s) {
        int space = s.indexOf(' ');
        return space < 0 ? "" : s.substring(space + 1);
    }

    static String safeFileName(String id) {
        return id.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    static String csvField(String s) {
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    // ======================================================================
    //  Building blocks
    // ======================================================================

    /** The body of a check: null if it passes, or what went wrong. */
    interface Body {
        String run(Student s) throws StudentException, CannotTest, BrokenTable;
    }

    /** One check: a short description of the call (for the report) and the code that runs it. */
    static final class Check {
        final String call;           // e.g. "get(\"cat\") on {6: [\"cat\"=3]} (8 buckets)"
        final boolean nullKey;       // put(null, value): only an IllegalArgumentException is right
        final Body body;

        Check(String call, boolean nullKey, Body body) {
            this.call = call;
            this.nullKey = nullKey;
            this.body = body;
        }
    }

    /** One test case: 1 mark, earned only if every check in it is right. */
    static final class TestCase {
        final int index;            // position in TESTS
        final Spec spec;
        final int number;           // 1, 2, ... within its method
        final String description;
        final List<Check> checks;

        TestCase(int index, Spec spec, int number, String description, List<Check> checks) {
            this.index = index;
            this.spec = spec;
            this.number = number;
            this.description = description;
            this.checks = checks;
        }
    }

    /** What happened in one test case, as the marker heard it from the test JVM. */
    static final class TestOutcome {
        final List<String> problems = new ArrayList<>();   // wrong answers, time-outs, a missing method
        final List<String> crashes = new ArrayList<>();    // unexpected exceptions
        final List<String> untestable = new ArrayList<>(); // why the test tables could not be set up
        String crashName;                                  // the first unexpected exception, e.g. "NullPointerException"
        boolean ended;
        boolean timedOut;
        boolean missing;
        boolean markerError;

        /** kindAndText is "FAIL text", "CRASH ExceptionName text", "TIMEOUT text", "MISSING text", "UNTESTABLE text" or "ERROR text". */
        void add(String kindAndText) {
            String kind = firstWord(kindAndText);
            String text = afterFirstWord(kindAndText);
            switch (kind) {
                case "CRASH":
                    crash(firstWord(text), afterFirstWord(text));
                    break;
                case "TIMEOUT":
                    timeOut(text);
                    break;
                case "MISSING":
                    missing = true;
                    problems.add(text);
                    break;
                case "UNTESTABLE":
                    untestable.add(text);
                    problems.add("cannot be tested: " + text);
                    break;
                case "ERROR":
                    markerError = true;
                    problems.add("MARKER ERROR: " + text);
                    break;
                default:
                    problems.add(text);
            }
        }

        void crash(String exceptionName, String text) {
            if (crashName == null) crashName = exceptionName;
            crashes.add(text);
        }

        void timeOut(String text) {
            timedOut = true;
            problems.add(text);
        }

        boolean passed() {
            return ended && problems.isEmpty() && crashes.isEmpty();
        }

        String status() {
            if (!crashes.isEmpty()) return "CRASH";
            if (markerError) return "ERROR";
            if (timedOut) return "TIMEOUT";
            if (missing || !untestable.isEmpty()) return "MISSING";
            return passed() ? "PASS" : "FAIL";
        }

        List<String> details() {
            List<String> all = new ArrayList<>(crashes);
            all.addAll(problems);
            return all;
        }
    }

    static final class RunResult {
        final Map<Integer, TestOutcome> outcomes = new HashMap<>();
        String setupProblem;   // set if the student's class cannot be tested at all
    }

    /** What a test JVM printed for the marker. */
    static final class JvmRun {
        final List<String> lines = new ArrayList<>();
        boolean finished;      // false if it was stopped for taking too long
        String errors = "";    // what it printed on stderr
    }

    /** The file chosen for marking. */
    static final class Found {
        final String where;    // how the report names it
        final byte[] bytes;
        final List<String> notes = new ArrayList<>();

        Found(String where, byte[] bytes) {
            this.where = where;
            this.bytes = bytes;
        }
    }

    static final class Compiled {
        final List<String> errors = new ArrayList<>();
        final List<String> classNames = new ArrayList<>();   // the top-level classes in the file
        String packageName = "";
        String className = CLASS_NAME;                       // with the package, if there is one
    }

    /** The marks and the report for one submission. */
    static final class Result {
        final String id;
        final List<String> report = new ArrayList<>();
        final Map<Spec, Integer> marks = new EnumMap<>(Spec.class);
        final Set<String> notes = new LinkedHashSet<>();     // short notes for grades.csv

        Result(String id) {
            this.id = id;
        }

        int total() {
            int sum = 0;
            for (int m : marks.values()) sum += m;
            return sum;
        }
    }

    /** A problem with the submission that makes it score 0 (no HashTable.java, not a zip, ...). */
    static final class Problem extends Exception {
        final String note;

        Problem(String message, String note) {
            super(message);
            this.note = note;
        }
    }

    /** The student's code threw something: always an unexpected exception, unless the check says otherwise. */
    static final class StudentException extends Exception {
        final Throwable thrown;
        final String context;

        StudentException(Throwable thrown, String context) {
            super(thrown);
            this.thrown = thrown;
            this.context = context;
        }

        /** The same exception, noting which step of a longer check threw it. */
        StudentException during(String step) {
            return new StudentException(thrown, context + ", during " + step);
        }
    }

    /** The marker cannot build or read a test table: the Node class, buckets, size or HashTable() was changed. */
    static final class CannotTest extends Exception {
        CannotTest(String message) {
            super(message);
        }
    }

    /** The student's table is in an impossible state afterwards (a chain that loops, buckets == null, ...). */
    static final class BrokenTable extends Exception {
        BrokenTable(String message) {
            super(message);
        }
    }
}
