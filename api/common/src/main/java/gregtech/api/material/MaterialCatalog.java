package gregtech.api.material;

import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBindings;
import gregtech.api.material.form.MaterialFormRule;
import gregtech.api.material.group.MaterialGroup;
import gregtech.api.material.group.MaterialGroupKey;
import gregtech.api.material.process.SpecialProcessMethod;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Session catalog. Unknown keys return empty. The revision is not a persistent material identity. */
public interface MaterialCatalog {
    long revision();
    /** Resolves names and aliases to real materials. Groups and sentinels return empty. */
    Optional<MaterialKey> resolve(String name);
    Optional<Material> find(MaterialKey key);
    List<Material> materials();
    Set<MaterialKey> members(DataKey tag);
    Optional<MaterialGroup> group(MaterialGroupKey key);
    /** All defined item forms, independent of platform registration. */
    Set<FormKey> forms();
    /** Item, block and fluid definition rules across all materials. */
    Set<MaterialFormRule> formRules();
    /** Special process declarations in publication order. Rules belong to each individual material. */
    List<SpecialProcessMethod> specialProcesses();
    /** Looks up a special process declaration by its namespaced identifier. */
    Optional<SpecialProcessMethod> specialProcess(DataKey id);
    /** Most recently published native bindings, independent of the definition snapshot. */
    MaterialFormBindings formBindings();
}
