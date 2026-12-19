package gregtech.content.material.catalog;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.MaterialDefinition.Declaration;
import gregtech.engine.recipe.data.JsonMaps;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;

/** Source-tree checks and deterministic index generation. Neither operation scans the runtime classpath. */
public final class MaterialCatalogTool {
    private MaterialCatalogTool() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Expected verify|update <material source root>");
        Path root = Path.of(args[1]);
        switch (args[0]) {
            case "update" -> update(root);
            case "verify" -> {
                var declarations = verify(root);
                // The fixture uses the actual classpath, linker, freeze and READY check.
                MaterialTestFixture.ensureInitialized();
                System.out.println("Verified " + declarations.size() + " built-in declarations; registry READY");
            }
            default -> throw new IllegalArgumentException("Unknown catalog command: " + args[0]);
        }
    }

    static void update(Path root) throws IOException {
        Files.write(root.resolve("index.json"), indexBytes(scan(root)));
    }

    static List<Declaration> verify(Path root) throws IOException {
        var paths = scan(root);
        var index = root.resolve("index.json");
        if (!Arrays.equals(indexBytes(paths), Files.readAllBytes(index))) reportIndexDifference(index, paths);

        var documents = new LinkedHashMap<String, CatalogFieldAudit>();
        var declarations = BuiltinMaterialCatalog.load(file -> {
            var document = read(root.resolve(file));
            documents.put(file, document);
            return document;
        });
        // A decode failure leaves some valid fields unread. Audit only after a successful decode.
        documents.forEach((file, document) -> document.check(file));
        CatalogReferences.check(declarations, paths, documents.get("groups.json"));
        return declarations;
    }

    private static CatalogFieldAudit read(Path file) {
        try {
            return new CatalogFieldAudit(JsonMaps.strictObject(Files.readString(file)));
        } catch (IOException e) {
            throw new IllegalArgumentException("Cannot read UTF-8 from " + file, e);
        }
    }

    private static List<String> scan(Path root) throws IOException {
        var paths = new ArrayList<String>();
        for (var entry : children(root)) {
            String name = entry.getFileName().toString();
            if (BuiltinMaterialCatalog.CATEGORIES.contains(name)) continue;
            if (!(name.equals("index.json") || name.equals("groups.json"))
                    || !Files.isRegularFile(entry, NOFOLLOW_LINKS))
                throw new IllegalArgumentException("Unexpected catalog entry: " + entry);
        }
        for (String category : BuiltinMaterialCatalog.CATEGORIES) {
            for (var entry : children(root.resolve(category))) {
                String path = category + "/" + entry.getFileName();
                if (!Files.isRegularFile(entry, NOFOLLOW_LINKS)
                        || !BuiltinMaterialCatalog.MATERIAL_PATH.matcher(path).matches())
                    throw new IllegalArgumentException("Invalid material file: " + path);
                paths.add(path);
            }
        }
        if (paths.isEmpty()) throw new IllegalArgumentException("Empty material catalog: " + root);
        return paths.stream().sorted().toList();
    }

    private static List<Path> children(Path directory) throws IOException {
        if (!Files.isDirectory(directory, NOFOLLOW_LINKS))
            throw new IllegalArgumentException("Expected a real directory: " + directory);
        try (var entries = Files.list(directory)) {
            return entries.toList();
        }
    }

    private static byte[] indexBytes(List<String> paths) {
        // Only the restricted ASCII paths accepted by scan() can reach this writer.
        String json =
                "{\n  \"version\": 1,\n  \"materials\": [\n    \"" + String.join("\",\n    \"", paths) + "\"\n  ]\n}\n";
        return json.getBytes(StandardCharsets.UTF_8);
    }

    private static void reportIndexDifference(Path index, List<String> expected) {
        CatalogFieldAudit document;
        List<String> actual;
        try {
            document = read(index);
            actual = BuiltinMaterialCatalog.index(document);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("index.json: " + e.getMessage(), e);
        }
        document.check("index.json");
        var missing = new ArrayList<>(expected);
        missing.removeAll(actual);
        var extra = new ArrayList<>(actual);
        extra.removeAll(expected);
        String problem = "non-canonical formatting";
        if (!missing.isEmpty() || !extra.isEmpty()) problem = "missing " + missing + ", extra " + extra;
        else if (!actual.equals(expected)) {
            int i = 0;
            while (actual.get(i).equals(expected.get(i))) i++;
            problem = "materials[" + i + "]: expected " + expected.get(i) + ", got " + actual.get(i);
        }
        throw new IllegalArgumentException("index.json: " + problem + "; run :core:updateMaterialIndex");
    }
}
