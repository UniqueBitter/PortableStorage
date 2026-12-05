// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MagnetRouterTest {

    @Test
    void 关档时什么都不收() {
        MagnetRouter.Split s = MagnetRouter.route(0, 64, 999);
        assertEquals(0, s.toInv());
        assertEquals(0, s.toStorage());
    }

    @Test
    void 背包优先档在背包装得下时全进背包() {
        MagnetRouter.Split s = MagnetRouter.route(1, 32, 64);
        assertEquals(32, s.toInv());
        assertEquals(0, s.toStorage());
    }

    @Test
    void 背包优先档装不下的部分进仓库() {
        MagnetRouter.Split s = MagnetRouter.route(1, 64, 10);
        assertEquals(10, s.toInv());
        assertEquals(54, s.toStorage());
    }

    @Test
    void 背包满了就全进仓库() {
        MagnetRouter.Split s = MagnetRouter.route(1, 64, 0);
        assertEquals(0, s.toInv());
        assertEquals(64, s.toStorage());
    }

    @Test
    void 仓库直达档无视背包空间() {
        MagnetRouter.Split s = MagnetRouter.route(2, 64, 999);
        assertEquals(0, s.toInv());
        assertEquals(64, s.toStorage());
    }

    @Test
    void 负的剩余空间按零处理() {
        MagnetRouter.Split s = MagnetRouter.route(1, 8, -5);
        assertEquals(0, s.toInv());
        assertEquals(8, s.toStorage());
    }
}
