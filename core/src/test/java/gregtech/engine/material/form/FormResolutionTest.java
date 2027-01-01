package gregtech.engine.material.form;

import static gregtech.engine.material.form.FormResolution.Priority.*;
import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialForm;
import gregtech.engine.material.form.FormResolution.Declaration;
import java.util.*;
import org.junit.jupiter.api.Test;

class FormResolutionTest {
    @Test
    void priorityAndExclusionAreIndependentOfInputOrder() {
        var tag = new Declaration<>(TAG_DISCOVERY, "dusts", Optional.of("dust"));
        var vanilla = new Declaration<>(UNIFICATION, "vanilla", Optional.of("gem"));
        var pack = new Declaration<>(PACK_OVERRIDE, "a", Optional.of("plate"));
        var exclude = new Declaration<String>(PACK_OVERRIDE, "b", Optional.empty());
        var explicit = new Declaration<>(EXPLICIT, "addon", Optional.of("stick"));
        for (var list : List.of(
                List.of(tag, vanilla, pack, exclude, explicit),
                List.of(vanilla, pack, exclude, tag),
                List.of(pack, tag, vanilla, pack),
                List.of(tag, exclude, vanilla))) {
            var shuffled = new ArrayList<>(list);
            var expected = FormResolution.resolve(list);
            for (int i = 0; i < 32; i++) {
                Collections.shuffle(shuffled, new Random(i));
                assertEquals(expected, FormResolution.resolve(shuffled));
            }
        }
        assertTrue(FormResolution.resolve(List.of(tag, pack, exclude)).conflict());
        assertTrue(
                FormResolution.resolve(List.of(tag, exclude, vanilla)).binding().isEmpty());
        assertEquals(
                Optional.of("stick"),
                FormResolution.resolve(List.of(pack, exclude, explicit)).binding());
        assertThrows(
                IllegalStateException.class,
                () -> FormResolution.resolve(
                        List.of(explicit, new Declaration<>(EXPLICIT, "other", Optional.of("bolt")))));
    }

    @Test
    void sameMaterialDoesNotEraseStructuralRoles() {
        var steel = new MaterialKey("Steel");
        var drill = new FormKey("toolHeadDrill");
        var roles = new HashMap<DataKey, MaterialForm.RoleValue>();
        roles.put(new DataKey("gt6ce", "base"), new MaterialForm.MaterialRef(steel));
        var assembled = new MaterialForm(drill, steel, roles);
        roles.clear();
        assertNotEquals(new MaterialForm(drill, steel, roles), assembled);
        assertThrows(UnsupportedOperationException.class, assembled.roles()::clear);
    }
}
