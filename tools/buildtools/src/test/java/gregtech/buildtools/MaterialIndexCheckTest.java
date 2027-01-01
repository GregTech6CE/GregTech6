package gregtech.buildtools;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MaterialIndexCheckTest {
    private static final String PKG = "gregtech.engine.material.";

    @TempDir
    Path dir;

    private void compile(String node, String... declarations) throws IOException {
        var args = new ArrayList<String>();
        args.add("-classpath");
        args.add(dir.resolve("core").toString());
        args.add("-d");
        args.add(dir.resolve(node).toString());
        for (int i = 0; i < declarations.length; i += 2) {
            var name = declarations[i];
            int split = name.lastIndexOf('.');
            var simple = name.substring(split + 1);
            var path = dir.resolve(simple + ".java");
            Files.writeString(
                    path,
                    "package " + name.substring(0, split) + "; public class " + simple + " { " + declarations[i + 1]
                            + " }");
            args.add(path.toString());
        }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(String[]::new)));
    }

    private void check() {
        MaterialIndexCheck.main(new String[] {
            dir.resolve("core").toString(), dir.resolve("node").toString()
        });
    }

    @Test
    void sharedDataAndCoordinationAreLegal() throws IOException {
        compile("core", PKG + "MaterialPublication", "", PKG + "ItemComposition", "MaterialPublication stamp;");
        compile(
                "node",
                PKG + "ItemMaterialForms",
                "MaterialPublication stamp; MaterialGeneration view;",
                PKG + "MaterialGeneration",
                "ItemMaterialForms forms; ItemComposition data;",
                PKG + "MaterialEquivalence",
                "ItemMaterialForms forms; ItemComposition data;");
        assertDoesNotThrow(this::check);
    }

    @Test
    void directDependency() throws IOException {
        compile("core", PKG + "FormIdentity", "");
        compile("node", PKG + "ItemMaterialRegistry", "FormIdentity wrong;");
        assertTrue(assertThrows(IllegalStateException.class, this::check)
                .getMessage()
                .contains(PKG + "ItemMaterialRegistry -> " + PKG + "FormIdentity"));
    }

    @Test
    void unclassifiedHelper() throws IOException {
        compile("core", PKG + "ItemComposition", "", PKG + "NewHelper", "ItemComposition data;");
        compile("node", PKG + "ItemMaterialForms", "NewHelper helper;");
        assertTrue(assertThrows(IllegalStateException.class, this::check)
                .getMessage()
                .contains(PKG + "ItemMaterialForms -> " + PKG + "NewHelper -> " + PKG + "ItemComposition"));
    }

    @Test
    void crossPackageAndNestedClass() throws IOException {
        compile(
                "core",
                PKG + "ItemComposition",
                "",
                PKG + "MaterialUnification",
                "",
                "gregtech.util.Helper",
                "static class Nested { " + PKG + "MaterialUnification consumer; }");
        compile("node", PKG + "form.FormIndex", "gregtech.util.Helper helper;");
        assertTrue(assertThrows(IllegalStateException.class, this::check)
                .getMessage()
                .contains(PKG + "form.FormIndex -> gregtech.util.Helper -> " + PKG + "MaterialUnification"));
    }

    @Test
    void unclassifiedMaterialTypesRequireReviewEvenIfUnused() throws IOException {
        compile("core", PKG + "FormIdentity", "", PKG + "ItemComposition", "");
        compile("node", PKG + "NewHelper", "");
        assertTrue(assertThrows(IllegalStateException.class, this::check)
                .getMessage()
                .contains("Unclassified"));
    }
}
