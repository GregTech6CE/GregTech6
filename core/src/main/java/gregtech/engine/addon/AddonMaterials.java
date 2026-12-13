package gregtech.engine.addon;

import gregtech.api.addon.AddonFailures;
import gregtech.api.addon.material.*;
import gregtech.api.internal.material.MaterialBridge;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComponent;
import gregtech.api.material.MaterialComposition;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.MaterialTarget;
import gregtech.api.mod.ModData;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialDefinition;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialInfoRegistry.CompositionSubmission;
import gregtech.engine.material.MaterialInfoRegistry.FormSubmission;
import gregtech.engine.material.MaterialItemDefinitions;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.*;

/** Queued addon materials and extra forms. GregTech drains this once, from {@link GTMaterialRegistry#init()}. */
public final class AddonMaterials {
    private static final List<String> METAL_FORMS = List.of(
            "DENSEPLATES",
            "DUSTS",
            "FOILS",
            "INGOTS",
            "MACHINE_CASINGS",
            "MOLTEN",
            "MULTIINGOTS",
            "MULTIPLATES",
            "PARTS",
            "PLATES",
            "STICKS",
            "WIRES");

    private final List<Submission> submissions = new ArrayList<>();
    private static final Map<GTMaterial, List<String>> OWNERS = new IdentityHashMap<>();

    private static volatile Map<FormPair, FormSubmission> acceptedForms = Map.of();
    private static final Set<GTMaterial> ORE_FORMS = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<GTMaterial> POLYMERS = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<GTMaterial> WIRES = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<QueuedByproducts> queuedByproducts = new ArrayList<>();

    public AddonMaterials(EarlyAddonContributors services) {
        services.discover(AddonMaterialContributor.class, AddonMaterialContributor::addonId, this::collect);
    }

    private record FormPair(MaterialKey material, FormKey form) {}

    /**
     * {@code polymer()} allows {@code plate} and {@code foil}. {@code wires()} allows {@code wireFine}.
     * Core materials and every other prefix keep {@code MaterialPrefix.isValidFor}.
     */
    public static boolean explicitPlateOrFoil(MaterialPrefix prefix, GTMaterial material) {
        if (prefix == null
                || material == null
                || !material.isValid()
                || GTMaterialRegistry.isCoreMaterial(material.resolve())) return false;
        String name = prefix.getName();
        GTMaterial resolved = material.resolve();
        if (("plate".equals(name) || "foil".equals(name)) && POLYMERS.contains(resolved)) return true;
        return "wireFine".equals(name) && WIRES.contains(resolved);
    }

    private static final Set<String> COAL =
            Set.of("Coal", "Charcoal", "CoalCoke", "Lignite", "LigniteCoke", "HydratedCoal", "PetroleumCoke");
    private static final Set<String> MEAT = Set.of("MeatRaw", "MeatCooked", "MeatRotten");

    private record Submission(
            String addonId,
            List<MaterialDefinition.Declaration> materials,
            Runnable link,
            List<SmeltingTargetDeclaration> smeltingTargets,
            List<SmeltingTargetRemoval> smeltingTargetRemovals,
            List<PrefixDeclaration> prefixes,
            List<OreDeclaration> ores,
            List<FormTag> formTags) {}

    private record OreDeclaration(String materialName, List<MaterialKey> byproducts) {}

    private record FormTag(String materialName, boolean polymer, boolean wires) {}

    private record QueuedByproducts(String addonId, GTMaterial material, List<MaterialKey> byproducts) {}

    private record Pending(
            String addonId, MaterialDefinition.Declaration definition, OreDeclaration ore, FormTag formTag) {}

    private void collect(String owner, AddonMaterialContributor contributor) {
        var declarations = List.copyOf(contributor.materials());
        warnDeclarationIssues(owner, declarations);
        contributor.materialInfo(MaterialInfoRegistry.addonRegistrar(owner));
        submissions.add(new Submission(
                owner,
                definitions(declarations),
                contributor::link,
                List.copyOf(contributor.smeltingTargets()),
                List.copyOf(contributor.smeltingTargetRemovals()),
                List.copyOf(contributor.prefixes()),
                oreDeclarations(declarations),
                formTags(declarations)));
    }

    private static void warnDeclarationIssues(String addonId, List<MaterialDeclaration> declarations) {
        for (MaterialDeclaration declaration : declarations) {
            if (declaration.meltingPoint() > declaration.boilingPoint())
                GTMaterialRegistry.warn("Addon '" + addonId + "' material '" + declaration.name()
                        + "' melts above its boiling point (" + declaration.meltingPoint()
                        + " > " + declaration.boilingPoint() + ")");
        }
    }

    private static List<MaterialDefinition.Declaration> definitions(List<MaterialDeclaration> declarations) {
        var definitions = new ArrayList<MaterialDefinition.Declaration>();
        for (MaterialDeclaration declaration : declarations) {
            var builder = MaterialDefinition.builder(1, declaration.name())
                    .displayName(declaration.displayName())
                    .color(declaration.color())
                    .chemicalFormula(declaration.formula())
                    .meltingPointKelvin(declaration.meltingPoint())
                    .boilingPointKelvin(declaration.boilingPoint())
                    .density(declaration.density());
            var forms = new ArrayList<String>();
            if (declaration.has(MaterialDeclaration.Feature.METAL)) {
                forms.addAll(METAL_FORMS);
                builder.properties(
                                MaterialProperty.METAL,
                                MaterialProperty.MELTING,
                                MaterialProperty.MOLTEN,
                                MaterialProperty.SMITHABLE)
                        .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN);
                if (declaration.meltingPoint() <= 1200)
                    builder.processingFlags(MaterialProcessingFlag.FURNACE, MaterialProcessingFlag.EXTRUDABLE_SIMPLE);
            } else if (declaration.has(MaterialDeclaration.Feature.DUST)) {
                forms.add("DUSTS");
            }
            if (declaration.has(MaterialDeclaration.Feature.ORES)) forms.add("ORES");
            if (declaration.has(MaterialDeclaration.Feature.GAS)) {
                forms.add("GASES");
                builder.gas();
            }
            if (declaration.has(MaterialDeclaration.Feature.LIQUID)) {
                forms.add("LIQUID");
                builder.liquid().processingFlags(MaterialProcessingFlag.THERMAL_LIQUID);
            }
            definitions.add(builder.forms(forms.toArray(String[]::new)).build());
        }
        return List.copyOf(definitions);
    }

    private static List<OreDeclaration> oreDeclarations(List<MaterialDeclaration> declarations) {
        var ores = new ArrayList<OreDeclaration>();
        for (MaterialDeclaration declaration : declarations) {
            if (!declaration.has(MaterialDeclaration.Feature.ORES)) continue;
            ores.add(new OreDeclaration(GTMaterial.sanitize(declaration.name()), declaration.oreByproducts()));
        }
        return List.copyOf(ores);
    }

    private static List<FormTag> formTags(List<MaterialDeclaration> declarations) {
        var tags = new ArrayList<FormTag>();
        for (MaterialDeclaration declaration : declarations) {
            if (!declaration.has(MaterialDeclaration.Feature.POLYMER)
                    && !declaration.has(MaterialDeclaration.Feature.WIRES)) continue;
            tags.add(new FormTag(
                    GTMaterial.sanitize(declaration.name()),
                    declaration.has(MaterialDeclaration.Feature.POLYMER),
                    declaration.has(MaterialDeclaration.Feature.WIRES)));
        }
        return List.copyOf(tags);
    }

    /** True when this addon material declared {@link MaterialDeclaration.Builder#ores()}. */
    public static boolean hasOreForm(GTMaterial material) {
        return material != null && material.isValid() && ORE_FORMS.contains(material.resolve());
    }

    public static boolean owns(GTMaterial material) {
        return material != null && OWNERS.containsKey(material.resolve());
    }

    /** First declaring addon, in addon-id order. Null for a built-in material. */
    public static String owner(GTMaterial material) {
        List<String> owners = owners(material);
        return owners.isEmpty() ? null : owners.get(0);
    }

    /** Declaring addons, in addon-id order. Empty for a built-in material. */
    public static List<String> owners(GTMaterial material) {
        if (material == null) return List.of();
        List<String> owners = OWNERS.get(material.resolve());
        return owners == null ? List.of() : List.copyOf(owners);
    }

    /**
     * Registry namespace of this material's generated items and fluids: its declaring addon,
     * or {@code gt6ce} for a built-in material. Multi-owner materials follow {@link #owner}.
     */
    public static String namespaceOf(GTMaterial material) {
        String owner = owner(material);
        return owner == null ? GregTechIdentity.MOD_ID : owner;
    }

    public static Collection<FormSubmission> acceptedForms() {
        return acceptedForms.values();
    }

    public static boolean accepts(MaterialKey material, FormKey form) {
        return acceptedForms.containsKey(new FormPair(material, form));
    }

    public static boolean accepts(String materialName, String prefixName) {
        return accepts(new MaterialKey(materialName), new FormKey(prefixName));
    }

    /** Called from material init after the built-in declarations and before linking. */
    public void installDefinitions() {
        Map<String, List<Pending>> grouped = new LinkedHashMap<>();
        Map<String, Pending> exactByLower = new LinkedHashMap<>();
        for (Submission submission : submissions) {
            for (MaterialDefinition.Declaration definition : submission.materials) {
                String exact = GTMaterial.sanitize(definition.name());
                String lower = exact.toLowerCase(Locale.ROOT);
                String registered = GTMaterialRegistry.registeredNameIgnoringCase(exact);
                if (registered != null) {
                    if (registered.equals(exact))
                        throw new IllegalStateException(coreNameCollision(submission.addonId, definition));
                    throw new IllegalStateException("Addon '" + submission.addonId + "' material '" + exact
                            + "' differs only by case from core material '" + registered + "'");
                }
                OreDeclaration ore = oreOf(submission, exact);
                FormTag formTag = formTagOf(submission, exact);
                Pending seen =
                        exactByLower.putIfAbsent(lower, new Pending(submission.addonId, definition, ore, formTag));
                if (seen != null && !seen.definition().name().equals(definition.name())) {
                    throw new IllegalStateException("Addon '" + submission.addonId + "' material '" + exact
                            + "' differs only by case from addon '" + seen.addonId() + "' material '"
                            + seen.definition().name() + "'");
                }
                grouped.computeIfAbsent(exact, ignored -> new ArrayList<>())
                        .add(new Pending(submission.addonId, definition, ore, formTag));
            }
        }
        List<String> names = new ArrayList<>(grouped.keySet());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        for (String name : names) {
            List<Pending> group = grouped.get(name);
            MaterialDefinition.Declaration first = group.get(0).definition();
            for (int i = 1; i < group.size(); i++) {
                MaterialDefinition.Declaration other = group.get(i).definition();
                String field = difference(first.material(), other.material());
                if (field == null && !first.info().equals(other.info())) field = "auxiliary information";
                if (field == null)
                    field = oreDifference(group.get(0).ore(), group.get(i).ore());
                if (field == null)
                    field = formTagDifference(
                            group.get(0).formTag(), group.get(i).formTag());
                if (field != null) {
                    throw new IllegalStateException(
                            "Addon '" + group.get(i).addonId() + "' material '" + name + "' field " + field
                                    + " does not match addon '" + group.get(0).addonId() + "'");
                }
            }
            GTMaterial material = GTMaterialRegistry.installAddonMaterial(first, GTMaterialRegistry.allocateAddonId());
            List<String> owners = new ArrayList<>();
            for (Pending pending : group) {
                if (!owners.contains(pending.addonId())) owners.add(pending.addonId());
            }
            material.setSourceMod(sourceMod(owners.get(0)));
            OWNERS.put(material.resolve(), owners);
            if (group.get(0).ore() != null) {
                ORE_FORMS.add(material.resolve());
                queuedByproducts.add(new QueuedByproducts(
                        group.get(0).addonId(),
                        material.resolve(),
                        group.get(0).ore().byproducts()));
            }
            FormTag tag = group.get(0).formTag();
            if (tag != null && tag.polymer()) POLYMERS.add(material.resolve());
            if (tag != null && tag.wires()) WIRES.add(material.resolve());
        }
    }

    private static OreDeclaration oreOf(Submission submission, String name) {
        for (OreDeclaration ore : submission.ores) if (ore.materialName().equals(name)) return ore;
        return null;
    }

    private static FormTag formTagOf(Submission submission, String name) {
        for (FormTag tag : submission.formTags) if (tag.materialName().equals(name)) return tag;
        return new FormTag(name, false, false);
    }

    private static String formTagDifference(FormTag left, FormTag right) {
        FormTag a = left == null ? new FormTag("", false, false) : left;
        FormTag b = right == null ? new FormTag("", false, false) : right;
        if (a.polymer() != b.polymer()) return "polymer";
        if (a.wires() != b.wires()) return "wires";
        return null;
    }

    private static String oreDifference(OreDeclaration left, OreDeclaration right) {
        if ((left == null) != (right == null)) return "ores";
        if (left != null && !left.byproducts().equals(right.byproducts())) return "oreByproducts";
        return null;
    }

    public Set<GTMaterial> declaredOreForms() {
        return Collections.unmodifiableSet(ORE_FORMS);
    }

    /** Byproduct names resolve after linking, so a list can name a material created in {@code link()}. */
    public void publishOreByproducts() {
        for (QueuedByproducts queued : queuedByproducts) {
            var resolved = new ArrayList<GTMaterial>();
            for (MaterialKey byproductKey : queued.byproducts) {
                String name = byproductKey.name();
                GTMaterial found = GTMaterialRegistry.get(name);
                if (!found.isValid())
                    throw new IllegalStateException("Addon '" + queued.addonId + "' ore byproduct of '"
                            + queued.material.getName() + "' uses unknown material '" + name + "'");
                GTMaterial byproduct = found.resolve();
                if (byproduct.has(MaterialProperty.HIDDEN))
                    throw new IllegalStateException("Addon '" + queued.addonId
                            + "' ore byproduct of '" + queued.material.getName() + "' cannot use hidden material '"
                            + byproduct.getName() + "'");
                resolved.add(byproduct);
            }
            if (queued.material.getByProducts().isEmpty()) {
                queued.material.addOreByProducts(resolved.toArray(GTMaterial[]::new));
                continue;
            }
            var existing = queued.material.getByProducts();
            if (existing.size() != resolved.size()) throw byproductMismatch(queued);
            for (int i = 0; i < existing.size(); i++) {
                if (existing.get(i) != resolved.get(i)) throw byproductMismatch(queued);
            }
        }
    }

    private static IllegalStateException byproductMismatch(QueuedByproducts queued) {
        return new IllegalStateException("Addon '" + queued.addonId + "' ore byproducts of '"
                + queued.material.getName() + "' do not match the existing byproducts");
    }

    /** Called after the built-in link, so callbacks can see core materials and link-time groups. */
    public void linkAddons(List<CompositionSubmission> compositions) {
        for (Submission submission : submissions) {
            try {
                submission.link.run();
            } catch (RuntimeException | Error failure) {
                throw AddonFailures.of("Addon '" + submission.addonId + "' material link failed", failure);
            }
        }
        applyTargetsAndCompositions(compositions);
    }

    /**
     * Addon prefixes register after every built-in prefix and before form checks.
     * A colliding name fails startup. Items for these prefixes are appended later.
     */
    public void publishPrefixes() {
        for (Submission submission : submissions) {
            for (PrefixDeclaration declaration : submission.prefixes) installPrefix(submission.addonId, declaration);
        }
    }

    private static void installPrefix(String addonId, PrefixDeclaration declaration) {
        if (declaration.block()) {
            installBlockPrefix(addonId, declaration);
            return;
        }
        MaterialPrefix existing = PrefixRegistry.conflict(declaration.name());
        if (existing != null)
            throw new IllegalStateException("Addon '" + addonId + "' prefix '" + declaration.name()
                    + "' already exists as '" + existing.getName() + "'");
        if (BlockPrefixRegistry.byName(declaration.name()) != null)
            throw new IllegalStateException(
                    "Addon '" + addonId + "' prefix '" + declaration.name() + "' already exists as a block prefix");
        Set<GTMaterial> selected = selectPrefixMaterials(addonId, declaration);
        long weight = declaration.amount();
        String label = (declaration.displayPrefix() + declaration.displaySuffix()).trim();
        MaterialPrefix.defineAddon(
                declaration.name(),
                label,
                declaration.displayPrefix(),
                declaration.displaySuffix(),
                weight,
                addonId,
                declaration.texture(),
                material -> selected.contains(material.resolve()));
    }

    private static void installBlockPrefix(String addonId, PrefixDeclaration declaration) {
        if (PrefixRegistry.conflict(declaration.name()) != null
                || BlockPrefixRegistry.byName(declaration.name()) != null)
            throw new IllegalStateException(
                    "Addon '" + addonId + "' block prefix '" + declaration.name() + "' already exists");
        Set<GTMaterial> selected = selectPrefixMaterials(addonId, declaration);
        long weight = declaration.amount();
        String label = (declaration.displayPrefix() + declaration.displaySuffix()).trim();
        BlockMaterialPrefix.defineAddon(
                declaration.name(),
                label,
                declaration.displayPrefix(),
                declaration.displaySuffix(),
                weight,
                addonId,
                declaration.texture(),
                declaration.oreDictionary(),
                material -> selected.contains(material.resolve()));
    }

    private static Set<GTMaterial> selectPrefixMaterials(String addonId, PrefixDeclaration declaration) {
        boolean positive = false;
        for (PrefixCondition condition : declaration.conditions()) if (condition.positive()) positive = true;
        var selected = Collections.newSetFromMap(new IdentityHashMap<GTMaterial, Boolean>());
        for (MaterialKey key : declaration.materials()) {
            String name = key.name();
            GTMaterial found = GTMaterialRegistry.get(name);
            if (!found.isValid())
                throw new IllegalStateException("Addon '" + addonId + "' prefix '" + declaration.name()
                        + "' uses unknown material '" + name + "'");
            GTMaterial material = found.resolve();
            if (material.has(MaterialProperty.HIDDEN))
                throw new IllegalStateException("Addon '" + addonId + "' prefix '" + declaration.name()
                        + "' cannot use hidden material '" + material.getName() + "'");
            if (!positive) {
                for (PrefixCondition condition : declaration.conditions()) {
                    if (!matches(condition, material))
                        throw new IllegalStateException("Addon '" + addonId
                                + "' prefix '" + declaration.name() + "' material '" + material.getName()
                                + "' does not match " + condition);
                }
            }
            selected.add(material);
        }
        if (positive) {
            for (GTMaterial material : GTMaterialRegistry.sortedMaterials()) {
                if (!material.isValid() || material.resolve() != material || material.has(MaterialProperty.HIDDEN))
                    continue;
                boolean matches = true;
                for (PrefixCondition condition : declaration.conditions()) {
                    if (!matches(condition, material)) {
                        matches = false;
                        break;
                    }
                }
                if (matches) selected.add(material);
            }
        }
        for (MaterialKey key : declaration.excludedMaterials()) {
            String name = key.name();
            GTMaterial found = GTMaterialRegistry.get(name);
            if (found.isValid()) selected.remove(found.resolve());
        }
        if (selected.isEmpty())
            throw new IllegalStateException(
                    "Addon '" + addonId + "' prefix '" + declaration.name() + "' matches no material");
        return selected;
    }

    private static boolean matches(PrefixCondition condition, GTMaterial material) {
        return switch (condition) {
            case HAS_TOOL_STATS -> material.getToolQuality() >= 1;
            case SMITHABLE -> material.has(MaterialProperty.SMITHABLE);
            case NOT_WOOD -> !material.has(MaterialProperty.WOOD);
            case NOT_COAL -> !COAL.contains(material.getName());
            case NOT_STONE -> !material.has(MaterialProperty.STONE);
            case NOT_FOOD -> !MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.FOOD);
            case NOT_MEAT -> !MEAT.contains(material.getName());
            case METAL -> material.has(MaterialProperty.METAL);
            case MOLTEN -> material.has(MaterialProperty.MOLTEN) || material.has(MaterialProperty.MELTING);
            case ALLOY -> material.has(MaterialProperty.ALLOY);
        };
    }

    /** Prefix checks happen after linking so a form can name a material created during link. */
    public static void publishForms(List<FormSubmission> requests) {
        var published = new LinkedHashMap<FormPair, FormSubmission>();
        for (var request : requests) {
            var canonical = resolveForm(request);
            published.putIfAbsent(new FormPair(canonical.material(), canonical.form()), canonical);
        }
        acceptedForms = Collections.unmodifiableMap(published);
    }

    private static FormSubmission resolveForm(FormSubmission request) {
        String addonId = request.addonId();
        String prefixName = request.form().name();
        String materialName = request.material().name();
        MaterialPrefix prefix = PrefixRegistry.byName(prefixName);
        GTMaterial material = GTMaterialRegistry.get(materialName);
        if (prefix == null) {
            if (BlockPrefixRegistry.byName(prefixName) != null)
                throw new IllegalStateException(
                        "Addon '" + addonId + "' form '" + prefixName + " / " + materialName + "' is a block prefix");
            throw new IllegalStateException(
                    "Addon '" + addonId + "' form '" + prefixName + " / " + materialName + "' uses an unknown prefix");
        }
        if (!material.isValid())
            throw new IllegalStateException("Addon '" + addonId + "' form '" + prefixName + " / " + materialName
                    + "' uses an unknown material");
        if (!MaterialItemDefinitions.candidatePrefixes().contains(prefix))
            throw new IllegalStateException("Addon '" + addonId + "' form '"
                    + prefix.getName() + " / " + material.resolve().getName()
                    + "' is not a generated form");
        if (!prefix.isValidFor(material.resolve()) && !explicitPlateOrFoil(prefix, material.resolve()))
            throw new IllegalStateException("Addon '" + addonId + "' form '"
                    + prefix.getName() + " / " + material.resolve().getName()
                    + "' is not valid for that material");
        String canonicalName = material.resolve().getName();
        if (materialName.equals(canonicalName) && prefixName.equals(prefix.getName())) return request;
        return new FormSubmission(
                addonId,
                materialName.equals(canonicalName) ? request.material() : new MaterialKey(canonicalName),
                prefixName.equals(prefix.getName()) ? request.form() : new FormKey(prefix.getName()));
    }

    private void applyTargetsAndCompositions(List<CompositionSubmission> compositions) {
        var smeltingRemovals = new ArrayList<GTMaterial>();
        var crucibleFlags = new IdentityHashMap<GTMaterial, Boolean>();
        var smeltingAssigned = Collections.newSetFromMap(new IdentityHashMap<GTMaterial, Boolean>());
        for (Submission submission : submissions) {
            for (SmeltingTargetDeclaration target : submission.smeltingTargets)
                applySmelting(submission.addonId, target, smeltingAssigned);
            for (SmeltingTargetRemoval removal : submission.smeltingTargetRemovals) {
                smeltingRemovals.add(
                        material(submission.addonId, removal.material().name(), "smelting target removal"));
            }
        }
        for (var submission : compositions)
            applyComposition(submission.addonId(), submission.composition(), crucibleFlags);
        for (GTMaterial material : smeltingRemovals) {
            MaterialBridge.updateProcess(
                    new MaterialKey(material.getName()), MaterialProcessKeys.SMELTING, Optional.empty());
            material.remove(MaterialProperty.MELTING);
        }
    }

    private static void applyComposition(
            String addonId, MaterialComposition composition, IdentityHashMap<GTMaterial, Boolean> flags) {
        GTMaterial material = material(addonId, composition.material().name(), "composition");
        var components = new ArrayList<MaterialComponent>();
        for (MaterialComposition.Part part : composition.parts()) {
            GTMaterial component = material(addonId, part.material().name(), "composition");
            if (component == material)
                throw new IllegalStateException(
                        "Addon '" + addonId + "' composition of '" + material.getName() + "' lists itself");
            components.add(MaterialComponent.of(component, part.amount()));
        }
        Boolean previous = flags.putIfAbsent(material, composition.crucible());
        if (previous != null && previous != composition.crucible()) {
            throw new IllegalStateException("Addon '" + addonId + "' composition of '" + material.getName()
                    + "' disagrees on the crucible flag");
        }
        if (material.hasComposition()) {
            if (!sameComposition(material, composition.divider(), components)) {
                throw new IllegalStateException("Addon '" + addonId + "' composition of '" + material.getName()
                        + "' does not match the existing composition");
            }
        } else {
            material.setComposition(composition.divider(), components.toArray(MaterialComponent[]::new));
        }
        MaterialInfoRegistry.recordLinkedComposition(material, composition.crucible());
    }

    private static boolean sameComposition(GTMaterial material, long divider, List<MaterialComponent> components) {
        if (material.getCompositionDivider() != divider) return false;
        var existing = material.getCompositionComponents();
        if (existing.size() != components.size()) return false;
        for (int i = 0; i < existing.size(); i++) {
            if (existing.get(i).material() != components.get(i).material()
                    || existing.get(i).amount() != components.get(i).amount()) return false;
        }
        return true;
    }

    private static void applySmelting(
            String addonId, SmeltingTargetDeclaration declaration, Set<GTMaterial> smeltingAssigned) {
        GTMaterial material = material(addonId, declaration.material().name(), "smelting target");
        GTMaterial target = material(addonId, declaration.target().name(), "smelting target");
        var key = new MaterialKey(material.getName());
        var current =
                MaterialBridge.currentProcess(key, MaterialProcessKeys.SMELTING).map(MaterialProcessRule::value);
        GTMaterial currentTarget = current.flatMap(value -> MaterialBridge.findMaterial(value.material()))
                .orElse(material)
                .resolve();
        long currentAmount = current.map(MaterialTarget::amount).orElse(0L);
        boolean same = currentTarget == target && currentAmount == declaration.amount();
        boolean untouched = currentTarget == material
                && currentAmount == GTValues.U
                && (!material.has(MaterialProperty.MELTING)
                        || (owns(material) && !smeltingAssigned.contains(material)));
        if (!untouched && !same)
            throw new IllegalStateException("Addon '" + addonId + "' smelting target for '" + material.getName()
                    + "' does not match the existing target");
        if (untouched) {
            var replacement = new MaterialTarget(new MaterialKey(target.getName()), declaration.amount());
            MaterialBridge.updateProcess(
                    key, MaterialProcessKeys.SMELTING, Optional.of(MaterialProcessRule.anyForm(replacement)));
            material.put(MaterialProperty.MELTING);
            smeltingAssigned.add(material);
        }
    }

    static GTMaterial material(String addonId, String name, String where) {
        GTMaterial found = GTMaterialRegistry.get(name);
        if (!found.isValid())
            throw new IllegalStateException(
                    "Addon '" + addonId + "' " + where + " uses unknown material '" + name + "'");
        return found.resolve();
    }

    /** Every material of one addon shares its entry; only a host declaration registers a mod once. */
    private static ModData sourceMod(String addonId) {
        return ModData.of(addonId, addonId);
    }

    private static String difference(MaterialDefinition left, MaterialDefinition right) {
        if (!left.displayName().equals(right.displayName())) return "displayName";
        if (left.color() != right.color()) return "color";
        if (left.texture() != right.texture()) return "texture";
        if (left.meltingPointKelvin() != right.meltingPointKelvin()) return "meltingPoint";
        if (left.boilingPointKelvin() != right.boilingPointKelvin()) return "boilingPoint";
        if (Float.floatToIntBits(left.density()) != Float.floatToIntBits(right.density())) return "density";
        if (!left.chemicalFormula().equals(right.chemicalFormula())) return "formula";
        if (!left.properties().equals(right.properties())) return "properties";
        if (!left.atomicProperties().equals(right.atomicProperties())) return "atomicProperties";
        if (left.alpha() != right.alpha()) return "alpha";
        return null;
    }

    private static String coreNameCollision(String addonId, MaterialDefinition.Declaration definition) {
        MaterialDefinition material = definition.material();
        GTMaterial existing = GTMaterialRegistry.get(material.name());
        return "Addon '" + addonId + "' material '" + material.name() + "' uses the same name as core material '"
                + existing.getName() + "' (id " + existing.getId() + ")";
    }
}
