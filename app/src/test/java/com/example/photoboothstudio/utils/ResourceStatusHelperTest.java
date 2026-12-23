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
    public void getTier_correctlyCategorizesResources() {
        assertEquals(ResourceStatusHelper.Tier.VIP, ResourceStatusHelper.getTier(true, 0));
        assertEquals(ResourceStatusHelper.Tier.VIP, ResourceStatusHelper.getTier(true, 100));
        assertEquals(ResourceStatusHelper.Tier.FREE, ResourceStatusHelper.getTier(false, 0));
        assertEquals(ResourceStatusHelper.Tier.PAID, ResourceStatusHelper.getTier(false, 50));
    }

    @Test
    public void getStatus_followsPriorityOwnedThenVipThenFreeThenNotPurchased() {
        List<String> owned = Arrays.asList("frame_1", "frame_vip_owned");

        assertEquals(ResourceStatusHelper.Status.OWNED,
                ResourceStatusHelper.getStatus("frame_1", false, 0, owned));
        assertEquals(ResourceStatusHelper.Status.OWNED,
                ResourceStatusHelper.getStatus("frame_vip_owned", true, 0, owned));
        assertEquals(ResourceStatusHelper.Status.VIP,
                ResourceStatusHelper.getStatus("frame_vip_unowned", true, 0, owned));
        assertEquals(ResourceStatusHelper.Status.FREE,
                ResourceStatusHelper.getStatus("frame_free", false, 0, owned));
        assertEquals(ResourceStatusHelper.Status.NOT_PURCHASED,
                ResourceStatusHelper.getStatus("frame_paid", false, 50, owned));

        assertEquals("Đã sở hữu", ResourceStatusHelper.Status.OWNED.getLabel());
        assertEquals("Miễn phí", ResourceStatusHelper.Status.FREE.getLabel());
        assertEquals("VIP", ResourceStatusHelper.Status.VIP.getLabel());
        assertEquals("Chưa mua", ResourceStatusHelper.Status.NOT_PURCHASED.getLabel());
    }

    @Test
    public void getPriceLabel_returnsCorrectFormat() {
        assertEquals("VIP", ResourceStatusHelper.getPriceLabel(true, 0));
        assertEquals("Miễn phí", ResourceStatusHelper.getPriceLabel(false, 0));
        assertEquals("50 Xu", ResourceStatusHelper.getPriceLabel(false, 50));
    }

    @Test
    public void getCtaText_returnsCorrectTextForStatuses() {
        assertEquals("Đã sở hữu", ResourceStatusHelper.getCtaText(ResourceStatusHelper.Status.OWNED, false));
        assertEquals("Dùng ngay", ResourceStatusHelper.getCtaText(ResourceStatusHelper.Status.FREE, false));
        assertEquals("Cần VIP", ResourceStatusHelper.getCtaText(ResourceStatusHelper.Status.VIP, false));
        assertEquals("Dùng ngay", ResourceStatusHelper.getCtaText(ResourceStatusHelper.Status.VIP, true));
        assertEquals("Mua ngay", ResourceStatusHelper.getCtaText(ResourceStatusHelper.Status.NOT_PURCHASED, false));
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

        // VIP resource is usable by VIP subscriber even if not in unlocked list (Option A)
        assertTrue(ResourceStatusHelper.canUse("vip_id", true, 0, owned, vipUser));
        assertFalse(ResourceStatusHelper.canUse("vip_id", true, 0, owned, regularUser));

        // Free non-VIP resource remains usable
        assertTrue(ResourceStatusHelper.canUse("free_id", false, 0, owned, regularUser));

        // Paid non-VIP resource not owned is locked
        assertFalse(ResourceStatusHelper.canUse("paid_id", false, 50, owned, regularUser));
        assertFalse(ResourceStatusHelper.canUse("paid_id", false, 50, owned, vipUser));
    }
}