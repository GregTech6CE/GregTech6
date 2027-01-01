package gregtech.content.cover;

/**
 * Marker for GT6CE blocks that host covers (or retain legacy {@code recoveryOnly} cover removal).
 *
 * <p>Implementations must enable {@link net.minecraft.world.level.block.state.BlockBehaviour.Properties#dynamicShape()}
 * (paired with {@code forceSolidOn()} for solid hosts) and delegate shape, collision, support,
 * redstone signal, step-on, removal, player-break, and loot-drop hooks through {@link CoverHostHooks}.</p>
 */
public interface CoverHostBlock extends net.minecraft.world.level.ItemLike {
    /** By-products alone do not save attached covers from an explosion. */
    default boolean isHostDrop(net.minecraft.world.item.ItemStack stack) {
        return stack.is(asItem());
    }

    /** Whether this host can emit cover redstone signals; {@code recoveryOnly} hosts return {@code false}. */
    default boolean coverSignalHost() {
        return true;
    }
}
