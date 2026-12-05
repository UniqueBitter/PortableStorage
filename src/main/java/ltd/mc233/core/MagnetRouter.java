// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.core;

/** 磁铁吸到一堆物品后, 决定多少进背包、多少直接进仓库。纯算术, 方便单测。 */
public final class MagnetRouter {

    private MagnetRouter() {}

    public record Split(int toInv, int toStorage) {}

    /**
     * @param mode      0=关, 1=优先塞背包(装不下的进仓库), 2=全部直接进仓库
     * @param stackSize 地上这堆物品的数量
     * @param freeSpace 背包还能装下多少个该物品
     */
    public static Split route(int mode, int stackSize, int freeSpace) {
        if (mode == 2) return new Split(0, stackSize);
        if (mode == 1) {
            int inv = Math.min(stackSize, Math.max(0, freeSpace));
            return new Split(inv, stackSize - inv);
        }
        return new Split(0, 0);
    }
}
