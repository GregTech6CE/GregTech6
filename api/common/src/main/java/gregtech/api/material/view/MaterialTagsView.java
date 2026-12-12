package gregtech.api.material.view;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.group.MaterialGroupKey;

/** Descriptive classification and substitution-group queries. Neither modifies physical material facts. */
public interface MaterialTagsView {
    java.util.Set<DataKey> tags(MaterialKey material);
    java.util.Set<MaterialKey> members(DataKey tag);
    java.util.Optional<MaterialGroupView> group(MaterialGroupKey key);
    default boolean contains(MaterialKey material, DataKey tag) { return tags(material).contains(tag); }
}
