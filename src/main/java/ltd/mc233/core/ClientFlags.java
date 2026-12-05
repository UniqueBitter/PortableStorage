// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.core;

/**
 * 客户端持有的一份"作弊开关"镜像。
 * <p>
 * 为什么需要它: 有些开关必须<b>两端都知道</b>才生效。挖掘速度就是典型 —— 破坏进度是客户端和
 * 服务端各算一遍的, 只改服务端的话玩家还得按满原本的时间; 只改客户端的话服务端判定不通过,
 * 方块会破了又长回来。所以服务端改完要把结果推给客户端存在这里。
 * <p>
 * 这个类刻意不碰任何客户端专属类, 服务端加载它也没有副作用。
 */
public final class ClientFlags {

    private ClientFlags() {}

    /** 挖掘加速倍数(/minespeed); 0 = 关。仅客户端读, 由服务端下发的同步包写。 */
    public static volatile int mineSpeed;
}
