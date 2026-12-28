package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Check each platform's compiled consumers without bootstrapping item or block registries. */
class FormQueryArchitectureTest {
    private static final String FORMS = "gregtech/engine/material/ItemMaterialForms";
    private static final String TAGS = "gregtech/engine/material/ItemFormTags";
    private static final String LEDGER = "gregtech/engine/material/ItemMaterialRegistry";
    private static final Set<String> NATIVE_TYPES =
            Set.of("gregtech/engine/material/MaterialFormItem", "gregtech/content/block/MaterialBlockLike");
    private static final Set<String> PRODUCERS =
            Set.of(FORMS, "gregtech/content/registry/GTBlocks", "gregtech/content/material/MaterialItemCompositions");

    @Test
    void consumersUseTheFormIndexAndNeitherIndexDerivesTheOther() throws Exception {
        var root = Path.of(ItemMaterialForms.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        var seen = new HashSet<String>();
        var violations = new TreeSet<String>();
        try (var files = Files.walk(root.resolve("gregtech"))) {
            for (var path : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                var reader = new ClassReader(Files.readAllBytes(path));
                var caller = reader.getClassName().split("\\$", 2)[0];
                seen.add(caller);
                reader.accept(checkCalls(caller, violations), ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
        }
        assertTrue(seen.containsAll(Set.of(FORMS, TAGS, LEDGER, "gregtech/content/logistics/FilterRules")));
        assertTrue(violations.isEmpty(), () -> String.join("\n", violations));
    }

    private static ClassVisitor checkCalls(String caller, Set<String> violations) {
        return new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String method, String desc, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        // The color handler calls the item's own tint method, not its identity getters.
                        if (NATIVE_TYPES.contains(type)
                                && !PRODUCERS.contains(caller)
                                && !caller.equals("gregtech/client/MaterialFluidClientRegistration"))
                            violations.add(caller + "." + method + " casts to " + type);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        // Ignition is a block callback, passed the native block itself.
                        boolean nativeQuery = NATIVE_TYPES.contains(owner)
                                && !PRODUCERS.contains(caller)
                                && !name.equals("getTintColor")
                                && !caller.equals("gregtech/content/hazard/MaterialBlockIgnition");
                        if (nativeQuery || crossesIndexes(caller, owner))
                            violations.add(caller + "." + method + " calls " + owner + "." + name);
                    }
                };
            }
        };
    }

    private static boolean crossesIndexes(String caller, String owner) {
        return (caller.equals(FORMS) || caller.equals(TAGS)) && owner.equals(LEDGER)
                || caller.equals(LEDGER) && (owner.equals(FORMS) || owner.equals(TAGS));
    }
}
