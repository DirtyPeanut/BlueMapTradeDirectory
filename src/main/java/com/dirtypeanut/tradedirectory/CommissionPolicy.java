package com.dirtypeanut.tradedirectory;

import org.bukkit.permissions.PermissionDefault;

record CommissionPolicy(boolean enabled, boolean shadow, PermissionDefault permission,
                        int rate, int dailyLimit, int customerLimit) {
    // One unit is 1/100 emerald. Daily limits apply across all of an owner's Homes.
    long credit(int spent, long today, long byCustomer) {
        if (!enabled || spent <= 0) return 0;
        long amount = (long)spent * rate;
        if (dailyLimit > 0) amount = Math.min(amount, dailyLimit * 100L - today);
        if (customerLimit > 0) amount = Math.min(amount, customerLimit * 100L - byCustomer);
        return Math.max(0, amount);
    }
}
