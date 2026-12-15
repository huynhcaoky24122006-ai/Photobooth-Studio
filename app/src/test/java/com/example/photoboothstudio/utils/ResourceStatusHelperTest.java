package com.example.photoboothstudio.utils;

import com.example.photoboothstudio.models.User;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ResourceStatusHelperTest {

    @Test
    public void getStatus_followsPriorityOwnedThenVipThenNotPurchased() {
        List<String> owned = Arrays.asList("frame_1", "frame_vip_owned");

        assertEquals(ResourceStatusHelper.Status.OWNED,
                ResourceStatusHelper.getStatus("frame_1", false, owned));
        assertEquals(ResourceStatusHelper.Status.OWNED,
                ResourceStatusHelper.getStatus("frame_vip_owned", true, owned));
        assertEquals(ResourceStatusHelper.Status.VIP,
                ResourceStatusHelper.getStatus("frame_vip_unowned", true, owned));
        assertEquals(ResourceStatusHelper.Status.NOT_PURCHASED,
                ResourceStatusHelper.getStatus("frame_paid", false, owned));

        assertEquals("Đã sở hữu", ResourceStatusHelper.Status.OWNED.getLabel());
        assertEquals("VIP", ResourceStatusHelper.Status.VIP.getLabel());
        assertEquals("Chưa mua", ResourceStatusHelper.Status.NOT_PURCHASED.getLabel());
    }

    @Test
    public void canUse_handlesOwnedVipSubscriptionAndFreeResources() {
        User regularUser = new User();
        regularUser.setVIP(false);

        User vipUser = new User();
        vipUser.setVIP(true);

        List<String> owned = Collections.singletonList("owned_id");

        // Owned resource is always usable
        assertTrue(ResourceStatusHelper.canUse("owned_id", true, 100, owned, regularUser));

        // VIP resource is usable by VIP subscriber even if not in unlocked list
        assertTrue(ResourceStatusHelper.canUse("vip_id", true, 100, owned, vipUser));
        assertFalse(ResourceStatusHelper.canUse("vip_id", true, 100, owned, regularUser));

        // Free non-VIP resource remains usable
        assertTrue(ResourceStatusHelper.canUse("free_id", false, 0, owned, regularUser));

        // Paid non-VIP resource not owned is locked
        assertFalse(ResourceStatusHelper.canUse("paid_id", false, 50, owned, regularUser));
        assertFalse(ResourceStatusHelper.canUse("paid_id", false, 50, owned, vipUser));
    }
}
