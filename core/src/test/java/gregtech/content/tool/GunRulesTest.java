package gregtech.content.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.GTMaterialRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies {@link GunRules#bulletBaseDamage} parity with runtime {@link GunRules#damage}. */
class GunRulesTest {
    @BeforeAll
    static void init() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void bulletBaseDamageMatchesFullPowerZeroQualityMobDamage() {
        var lead = GTMaterialRegistry.get("Lead");
        var zeroQuality = GTMaterialRegistry.get("Water");
        assertEquals(0, zeroQuality.getToolQuality());

        for (String gunId : new String[] {"pistol", "carbine", "rifle"}) {
            var gun = GunRules.of(gunId);
            float expected = GunRules.damage(gun, zeroQuality, lead, gun.power(), false);
            assertEquals(expected, GunRules.bulletBaseDamage(gun, lead), 1e-5F, gunId);
        }

        float small = GunRules.bulletBaseDamage(GunRules.of("pistol"), lead);
        float medium = GunRules.bulletBaseDamage(GunRules.of("carbine"), lead);
        float large = GunRules.bulletBaseDamage(GunRules.of("rifle"), lead);
        assertTrue(small > 0F);
        assertEquals(small * 2F, medium, 1e-4F);
        assertEquals(small * 3F, large, 1e-4F);
    }
}
