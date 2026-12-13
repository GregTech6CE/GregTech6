package gregtech.api.addon.material;

import gregtech.api.material.MaterialKey;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MaterialDeclarationTest {
    @Test
    void missingKeyAndByproductHaveContext() {
        assertEquals("key", assertThrows(NullPointerException.class, () -> new MaterialDeclaration(
                null, "Test", 0, 300, 1000, 1, "", Set.of(), List.of())).getMessage());
        var error = assertThrows(IllegalArgumentException.class, () -> new MaterialDeclaration(
                new MaterialKey("Test"), "Test", 0, 300, 1000, 1, "",
                Set.of(MaterialDeclaration.Feature.ORES), Collections.singletonList(null)));
        assertTrue(error.getMessage().contains("Test") && error.getMessage().contains("oreByproducts"));
    }

    @Test
    void invalidByproductsDoNotEnableOresOrReplaceValidValues() {
        var builder = MaterialDeclaration.builder("Test");
        assertThrows(IllegalArgumentException.class, () -> builder.oreByproducts("Iron", null));
        assertFalse(builder.build().has(MaterialDeclaration.Feature.ORES));
        builder.oreByproducts("Gold");
        assertThrows(IllegalArgumentException.class, () -> builder.oreByproducts("Bad Id"));
        assertEquals(List.of(new MaterialKey("Gold")), builder.build().oreByproducts());
    }
}
