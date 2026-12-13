package gregtech.engine.material;

import gregtech.api.internal.material.PublishedMaterial;
import gregtech.api.material.DataKey;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.Material;
import gregtech.api.material.MaterialCatalog;
import gregtech.api.material.MaterialInfo;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBinding;
import gregtech.api.material.form.MaterialFormBindings;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.form.MaterialFormRule;
import gregtech.api.material.group.MaterialGroup;
import gregtech.api.material.group.MaterialGroupKey;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.SpecialProcessMethod;
import gregtech.api.material.process.SpecialProcessValue;
import gregtech.api.material.property.MaterialMetadata;
import gregtech.api.material.property.MaterialProperties;
import gregtech.api.material.property.PropertyKey;
import gregtech.content.data.FluidCatalog;
import gregtech.content.material.MaterialDefinitions;
import gregtech.engine.addon.AddonMaterials;
import java.util.*;

/** Captures intrinsic definitions after every legal addon callback, independent of later native content. */
public final class MaterialViews {
    private MaterialViews() {}

    private record TagFacts(String owner, Set<DataKey> includes) {}

    private record GroupFacts(
            String owner, String displayName, Set<MaterialKey> materials, Set<MaterialGroupKey> includedGroups) {}

    private static MaterialCatalog published;
    private static long contentRevision;
    private static volatile MaterialFormBindings formBindings = new MaterialFormBindings() {
        public Set<MaterialFormBinding> find(MaterialKey material) {
            return Set.of();
        }
    };

    static void publish() {
        var builders = new LinkedHashMap<MaterialKey, MaterialMetadata.Builder>();
        var properties = new LinkedHashMap<MaterialKey, Map<PropertyKey<?>, Object>>();
        var types = new LinkedHashMap<DataKey, Class<?>>();
        var origins = new LinkedHashMap<String, String>();
        var directTagMembers = new LinkedHashMap<DataKey, Set<MaterialKey>>();
        var tagFacts = new LinkedHashMap<DataKey, TagFacts>();
        var specialProcessMethods = new LinkedHashMap<DataKey, SpecialProcessMethod>();
        for (var method : MaterialInfoRegistry.specialProcesses())
            specialProcessMethods.put(method.process().id(), method);
        for (GTMaterial material : GTMaterialRegistry.sortedMaterials()) {
            if (material.resolve() != material) continue;
            var definition = MaterialDefinitions.find(material.getName());
            var relations = MaterialInfoRegistry.relationsForPublication(material.getName());
            if (!material.isValid() || definition != null && relations.group()) continue;
            var builder = MaterialMetadata.builder()
                    .property(MaterialProperties.MELTING_POINT, material.getMeltingPoint())
                    .property(MaterialProperties.BOILING_POINT, material.getBoilingPoint())
                    .property(MaterialProperties.DENSITY, material.getDensity())
                    .property(MaterialProperties.MASS, material.getMass())
                    .property(MaterialProperties.FORMULA, material.getTooltipChemical());
            for (var flag : material.getProperties())
                builder.flag(new DataKey("gt6ce", flag.name().toLowerCase(java.util.Locale.ROOT)));
            if (definition != null)
                for (String tag : relations.classifications()) {
                    var key = new DataKey("gt6ce", tag);
                    builder.tag(key);
                    tagFacts.putIfAbsent(key, new TagFacts("gt6ce", Set.of()));
                }
            var key = new MaterialKey(material.getName());
            MaterialInfoRegistry.processesForPublication(key).rules().forEach((process, rules) -> {
                var method = specialProcessMethods.get(process.id());
                if (method == null || !method.process().equals(process)) return;
                for (var rule : rules) {
                    DataKey tag = rule.value() instanceof SpecialProcessValue.Target
                            ? method.targetTag()
                            : rule.value() instanceof SpecialProcessValue.Reagent ? method.reagentTag() : null;
                    if (tag == null) continue;
                    builder.tag(tag);
                    var owner = method.process().id().namespace();
                    var previous = tagFacts.putIfAbsent(tag, new TagFacts(owner, Set.of()));
                    if (previous != null && !previous.owner().equals(owner))
                        throw new IllegalArgumentException(
                                "Special process tag " + tag + " conflicts with owner " + previous.owner());
                }
            });
            builders.put(key, builder);
            properties.put(key, new LinkedHashMap<>());
            for (var property : builder.build().keys()) types.put(property.id(), property.type());
        }
        for (var submission : MaterialInfoRegistry.metadataSubmissions()) {
            var declaration = submission.declaration();
            GTMaterial material = GTMaterialRegistry.get(declaration.material().name());
            var key = material.isValid() ? new MaterialKey(material.getName()) : null;
            if (key == null || !builders.containsKey(key))
                throw new IllegalArgumentException(
                        "Addon '" + submission.addonId() + "' metadata uses unknown real material '"
                                + declaration.material().name() + "'");
            var metadata = declaration.metadata();
            var builder = builders.get(key);
            for (var tag : metadata.tags()) {
                requireNamespace(submission.addonId(), tag);
                builder.tag(tag);
                var previous = tagFacts.putIfAbsent(tag, new TagFacts(submission.addonId(), Set.of()));
                if (previous != null && !previous.owner().equals(submission.addonId()))
                    throw new IllegalArgumentException("Addon '" + submission.addonId() + "' material tag '" + tag
                            + "' conflicts with owner '" + previous.owner() + "'");
            }
            for (var flag : metadata.flags()) {
                requireNamespace(submission.addonId(), flag);
                builder.flag(flag);
            }
            for (var property : metadata.keys()) {
                requireNamespace(submission.addonId(), property.id());
                var previousType = types.putIfAbsent(property.id(), property.type());
                if (previousType != null && previousType != property.type())
                    throw new IllegalArgumentException(
                            "Addon '" + submission.addonId() + "' property type conflict: " + property.id());
                addProperty(submission.addonId(), key, property, metadata, builder, properties.get(key), origins);
            }
        }
        for (var submission : MaterialInfoRegistry.tagSubmissions()) {
            GTMaterial material = GTMaterialRegistry.get(submission.material().name());
            if (!material.isValid())
                throw new IllegalArgumentException("Addon '" + submission.addonId() + "' tag uses unknown material '"
                        + submission.material().name() + "'");
            var key = new MaterialKey(material.getName());
            var builder = builders.get(key);
            if (builder == null)
                throw new IllegalArgumentException("Addon '" + submission.addonId() + "' cannot tag non-material '"
                        + submission.material().name() + "'");
            builder.tag(submission.tag());
            var previous = tagFacts.putIfAbsent(submission.tag(), new TagFacts(submission.addonId(), Set.of()));
            if (previous != null && !previous.owner().equals(submission.addonId()))
                throw new IllegalArgumentException("Addon '" + submission.addonId() + "' material tag '"
                        + submission.tag() + "' conflicts with owner '" + previous.owner() + "'");
        }
        var metadataByKey = new LinkedHashMap<MaterialKey, MaterialMetadata>();
        for (var entry : builders.entrySet()) {
            var metadata = entry.getValue().build();
            metadataByKey.put(entry.getKey(), metadata);
            for (var tag : metadata.tags()) {
                directTagMembers
                        .computeIfAbsent(tag, ignored -> new LinkedHashSet<>())
                        .add(entry.getKey());
            }
        }
        for (var submission : MaterialInfoRegistry.tagDeclarationSubmissions()) {
            var tag = submission.declaration().tag();
            requireNamespace(submission.addonId(), tag);
            var facts =
                    new TagFacts(submission.addonId(), submission.declaration().includes());
            var previous = tagFacts.putIfAbsent(tag, facts);
            if (previous != null) {
                if (!previous.owner().equals(submission.addonId()))
                    throw new IllegalArgumentException("Addon '" + submission.addonId() + "' material tag '" + tag
                            + "' conflicts with owner '" + previous.owner() + "'");
                var includes = new LinkedHashSet<>(previous.includes());
                includes.addAll(facts.includes());
                tagFacts.put(tag, new TagFacts(submission.addonId(), Set.copyOf(includes)));
            }
        }
        for (var facts : tagFacts.values())
            for (var included : facts.includes())
                if (!tagFacts.containsKey(included))
                    throw new IllegalArgumentException(
                            "Material tag '" + included + "' referenced by a tag declaration is unknown");
        var tagMembers = new LinkedHashMap<DataKey, Set<MaterialKey>>();
        for (var tag : tagFacts.keySet())
            tagMembers.put(tag, resolveTagMembers(tag, tagFacts, directTagMembers, tagMembers, new LinkedHashSet<>()));
        var materialTags = new LinkedHashMap<MaterialKey, Set<DataKey>>();
        for (var material : metadataByKey.keySet()) materialTags.put(material, new LinkedHashSet<>());
        tagMembers.forEach((tag, members) -> {
            for (var material : members) materialTags.get(material).add(tag);
        });

        var groupFacts = new LinkedHashMap<MaterialGroupKey, GroupFacts>();
        for (var declaration : MaterialDefinitions.declarations()) {
            var definition = declaration.material();
            var relations = MaterialInfoRegistry.relationsForPublication(definition.name());
            if (!relations.group()) continue;
            var key = groupKey(definition.name());
            var groupMaterials = new LinkedHashSet<MaterialKey>();
            var includedGroups = new LinkedHashSet<MaterialGroupKey>();
            for (var member : relations.members()) {
                var memberDefinition = MaterialDefinitions.find(member);
                if (memberDefinition != null
                        && MaterialInfoRegistry.relationsForPublication(memberDefinition.name())
                                .group()) {
                    includedGroups.add(groupKey(memberDefinition.name()));
                    continue;
                }
                var material = GTMaterialRegistry.get(member);
                if (!material.isValid())
                    throw new IllegalArgumentException("Unknown group member: " + definition.name() + " -> " + member);
                groupMaterials.add(new MaterialKey(material.getName()));
            }
            putGroup(
                    groupFacts,
                    key,
                    new GroupFacts(
                            "gt6ce", definition.displayName(), Set.copyOf(groupMaterials), Set.copyOf(includedGroups)),
                    "built-in catalog");
        }
        for (var submission : MaterialInfoRegistry.groupSubmissions()) {
            var declaration = submission.declaration();
            requireNamespace(submission.addonId(), declaration.key().id());
            putGroup(
                    groupFacts,
                    declaration.key(),
                    new GroupFacts(
                            submission.addonId(),
                            declaration.displayName(),
                            declaration.materials(),
                            declaration.includedGroups()),
                    "addon '" + submission.addonId() + "'");
        }
        for (var facts : groupFacts.values()) {
            for (var member : facts.materials())
                if (!metadataByKey.containsKey(member))
                    throw new IllegalArgumentException(
                            "Material group references unknown material '" + member.name() + "'");
            for (var included : facts.includedGroups())
                if (!groupFacts.containsKey(included))
                    throw new IllegalArgumentException(
                            "Material group references unknown group '" + included.id() + "'");
        }
        var groups = new LinkedHashMap<MaterialGroupKey, MaterialGroup>();
        for (var entry : groupFacts.entrySet())
            groups.put(
                    entry.getKey(),
                    new MaterialGroup(
                            entry.getKey(),
                            entry.getValue().displayName(),
                            resolveGroupMembers(entry.getKey(), groupFacts, groups, new LinkedHashSet<>())));

        var typedFormRules = new LinkedHashMap<MaterialKey, Set<MaterialFormRule>>();
        var allForms = new LinkedHashSet<FormKey>();
        for (var material : metadataByKey.keySet()) {
            typedFormRules.put(material, new LinkedHashSet<>());
        }
        for (var definition : MaterialItemDefinitions.all()) {
            GTMaterial material = definition.material().resolve();
            if (!material.isValid()) continue;
            var materialKey = new MaterialKey(material.getName());
            if (!typedFormRules.containsKey(materialKey)) continue;
            var form = new FormKey(definition.prefix().getName());
            allForms.add(form);
            typedFormRules
                    .get(materialKey)
                    .add(new MaterialFormRule(
                            form,
                            MaterialFormKind.ITEM,
                            definition.prefix().getMaterialWeight(),
                            AddonMaterials.accepts(materialKey, form),
                            "material item definition"));
        }
        for (var definition : MaterialBlockDefinitions.all()) {
            GTMaterial material = definition.material().resolve();
            if (!material.isValid()) continue;
            var materialKey = new MaterialKey(material.getName());
            if (!typedFormRules.containsKey(materialKey)) continue;
            typedFormRules
                    .get(materialKey)
                    .add(new MaterialFormRule(
                            new FormKey(definition.prefix().getName()),
                            MaterialFormKind.BLOCK,
                            definition.prefix().getMaterialWeight(),
                            false,
                            "material block definition"));
        }
        for (var entry : FluidCatalog.all().values()) {
            String materialName = entry.boundMaterialName();
            if (materialName == null) continue;
            GTMaterial material = GTMaterialRegistry.get(materialName);
            if (!material.isValid()) continue;
            var rules = typedFormRules.get(new MaterialKey(material.getName()));
            if (rules != null)
                rules.add(new MaterialFormRule(
                        new FormKey(entry.materialForm()), MaterialFormKind.FLUID, 0, false, "fluid catalog"));
        }
        var waterRules = typedFormRules.get(new MaterialKey("Water"));
        if (waterRules != null)
            waterRules.add(
                    new MaterialFormRule(new FormKey("liquid"), MaterialFormKind.FLUID, 0, false, "vanilla water"));
        var immutableAllForms = Set.copyOf(allForms);
        var allRules = typedFormRules.values().stream()
                .flatMap(Set::stream)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        var materials = new LinkedHashMap<MaterialKey, Material>();
        metadataByKey.forEach((key, metadata) -> {
            var material = GTMaterialRegistry.get(key.name());
            String owner = AddonMaterials.owns(material) ? AddonMaterials.owner(material) : "gt6ce";
            var info = new MaterialInfo(
                    material.getId(),
                    material.getTranslationKey(),
                    material.getDisplayNameFallback(),
                    material.getColor(),
                    owner);
            var processes = MaterialInfoRegistry.processesForPublication(key);
            var rules = typedFormRules.get(key);
            validateProcessForms(key, processes.rules(), rules);
            materials.put(key, new PublishedMaterial(key, info, metadata, materialTags.get(key), rules, processes));
        });
        var indexed = Map.copyOf(materials);
        var ordered = List.copyOf(materials.values());
        var methods = List.copyOf(specialProcessMethods.values());
        var aliases = new LinkedHashMap<String, MaterialKey>();
        GTMaterialRegistry.registeredNames().forEach((name, material) -> {
            GTMaterial canonical = material.resolve();
            if (!canonical.isValid()) return;
            var key = new MaterialKey(canonical.getName());
            if (indexed.containsKey(key)) aliases.put(name, key);
        });
        published = new MaterialCatalog() {
            public long revision() {
                return MaterialPublication.current().materialRevision();
            }

            public Optional<MaterialKey> resolve(String name) {
                return Optional.ofNullable(aliases.get(GTMaterial.sanitize(java.util.Objects.requireNonNull(name))));
            }

            public Set<MaterialKey> members(DataKey tag) {
                return tagMembers.getOrDefault(Objects.requireNonNull(tag), Set.of());
            }

            public Optional<MaterialGroup> group(MaterialGroupKey key) {
                return Optional.ofNullable(groups.get(Objects.requireNonNull(key)));
            }

            public Optional<Material> find(MaterialKey key) {
                return Optional.ofNullable(indexed.get(java.util.Objects.requireNonNull(key)));
            }

            public List<Material> materials() {
                return ordered;
            }

            public Set<FormKey> forms() {
                return immutableAllForms;
            }

            public Set<MaterialFormRule> formRules() {
                return allRules;
            }

            public MaterialFormBindings formBindings() {
                return formBindings;
            }

            public List<SpecialProcessMethod> specialProcesses() {
                return methods;
            }

            public Optional<SpecialProcessMethod> specialProcess(DataKey id) {
                return Optional.ofNullable(specialProcessMethods.get(Objects.requireNonNull(id)));
            }
        };
    }

    private static void requireNamespace(String addonId, DataKey key) {
        if (!addonId.equals(key.namespace()))
            throw new IllegalArgumentException("Addon '" + addonId + "' cannot declare key " + key);
    }

    private static void validateProcessForms(
            MaterialKey material,
            Map<MaterialProcessKey<?>, List<MaterialProcessRule<?>>> processes,
            Set<MaterialFormRule> formRules) {
        if (processes.isEmpty()) return;
        var allowed = formRules.stream().map(MaterialFormRule::form).collect(java.util.stream.Collectors.toSet());
        processes.forEach((process, rules) -> {
            for (var rule : rules)
                for (var form : rule.forms())
                    if (!allowed.contains(form))
                        throw new IllegalArgumentException("Material " + material.name() + " process " + process.id()
                                + " names missing form '" + form.name() + "'");
        });
    }

    private static MaterialGroupKey groupKey(String name) {
        return new MaterialGroupKey(new DataKey("gt6ce", name.toLowerCase(java.util.Locale.ROOT)));
    }

    private static void putGroup(
            Map<MaterialGroupKey, GroupFacts> groups, MaterialGroupKey key, GroupFacts facts, String source) {
        var previous = groups.putIfAbsent(key, facts);
        if (previous != null)
            throw new IllegalArgumentException("Material group '" + key.id() + "' from " + source
                    + " conflicts with owner '" + previous.owner() + "'");
    }

    private static Set<MaterialKey> resolveTagMembers(
            DataKey tag,
            Map<DataKey, TagFacts> declarations,
            Map<DataKey, Set<MaterialKey>> directMembers,
            Map<DataKey, Set<MaterialKey>> resolved,
            Set<DataKey> path) {
        var memo = resolved.get(tag);
        if (memo != null) return memo;
        if (!path.add(tag)) throw new IllegalArgumentException("Material tag inclusion cycle: " + tag);
        var members = new LinkedHashSet<>(directMembers.getOrDefault(tag, Set.of()));
        for (var included : declarations.get(tag).includes())
            members.addAll(resolveTagMembers(included, declarations, directMembers, resolved, path));
        path.remove(tag);
        var immutable = Set.copyOf(members);
        resolved.put(tag, immutable);
        return immutable;
    }

    private static <T> void addProperty(
            String addonId,
            MaterialKey material,
            PropertyKey<T> property,
            MaterialMetadata metadata,
            MaterialMetadata.Builder builder,
            Map<PropertyKey<?>, Object> properties,
            Map<String, String> origins) {
        var value = metadata.property(property).orElseThrow();
        var previous = properties.putIfAbsent(property, value);
        String origin = material.name() + "/" + property.id();
        if (previous != null && !previous.equals(value))
            throw new IllegalArgumentException("Addon '" + addonId + "' metadata field " + origin
                    + " disagrees with addon '" + origins.get(origin) + "'");
        if (previous == null) {
            builder.property(property, value);
            origins.put(origin, addonId);
        }
    }

    private static Set<MaterialKey> resolveGroupMembers(
            MaterialGroupKey key,
            Map<MaterialGroupKey, GroupFacts> declarations,
            Map<MaterialGroupKey, MaterialGroup> resolved,
            Set<MaterialGroupKey> path) {
        var done = resolved.get(key);
        if (done != null) return done.members();
        if (!path.add(key)) throw new IllegalArgumentException("Material group cycle: " + key.id());
        var result = new LinkedHashSet<MaterialKey>();
        result.addAll(declarations.get(key).materials());
        for (var included : declarations.get(key).includedGroups())
            result.addAll(resolveGroupMembers(included, declarations, resolved, path));
        path.remove(key);
        var members = Set.copyOf(result);
        resolved.put(key, new MaterialGroup(key, declarations.get(key).displayName(), members));
        return members;
    }

    public static MaterialCatalog catalog() {
        if (GTMaterialRegistry.registrationPhase() != GTMaterialRegistry.RegistrationPhase.READY || published == null)
            throw new IllegalStateException(
                    "Material catalog is not ready (" + GTMaterialRegistry.registrationPhase() + ")");
        return published;
    }

    /** Publishes registered native forms after the platform registry has finished binding content. */
    public static synchronized void publishContent(List<MaterialFormBinding> bindings) {
        if (GTMaterialRegistry.registrationPhase() != GTMaterialRegistry.RegistrationPhase.READY || published == null)
            throw new IllegalStateException("Material definitions must be READY before content bindings");
        var byMaterial = new LinkedHashMap<MaterialKey, Set<MaterialFormBinding>>();
        for (var material : published.materials()) byMaterial.put(material.key(), new LinkedHashSet<>());
        for (var binding : bindings) {
            var values = byMaterial.get(binding.material());
            if (values == null)
                throw new IllegalArgumentException("Native form binding uses unknown material "
                        + binding.material().name());
            var matchingRules = published.find(binding.material()).orElseThrow().formRules().stream()
                    .filter(rule -> rule.form().equals(binding.form()))
                    .toList();
            if (!matchingRules.isEmpty() && matchingRules.stream().noneMatch(rule -> rule.kind() == binding.kind()))
                throw new IllegalArgumentException("Native form binding kind conflicts with definition rule: "
                        + binding.material().name() + " / " + binding.form().name() + " / " + binding.kind());
            values.add(binding);
        }
        var immutable = new LinkedHashMap<MaterialKey, Set<MaterialFormBinding>>();
        byMaterial.forEach((material, values) -> immutable.put(material, Set.copyOf(values)));
        formBindings = new MaterialFormBindings() {
            public Set<MaterialFormBinding> find(MaterialKey material) {
                return immutable.getOrDefault(java.util.Objects.requireNonNull(material), Set.of());
            }
        };
        contentRevision++;
    }

    public static synchronized long contentRevision() {
        return contentRevision;
    }
}
