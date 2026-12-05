// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 顺带验证 PinIn 能在 Minecraft 自带的 fastutil(8.5.12) 上正常工作 ——
 * 构建脚本把 PinIn 的传递 fastutil 排掉了, 这些用例就是那个决定的护栏。
 */
class PinInUtilTest {

    @Test
    void 空搜索词匹配一切() {
        assertTrue(PinInUtil.matches("钻石剑", ""));
        assertTrue(PinInUtil.matches("钻石剑", null));
    }

    @Test
    void 首字母缩写能匹配中文() {
        assertTrue(PinInUtil.matches("钻石剑", "zsj"));
        assertTrue(PinInUtil.matches("红石中继器", "hszjq"));
    }

    @Test
    void 全拼能匹配中文() {
        assertTrue(PinInUtil.matches("钻石剑", "zuanshi"));
    }

    @Test
    void 英文子串照常匹配() {
        assertTrue(PinInUtil.matches("diamond sword", "sword"));
        assertTrue(PinInUtil.matches("Diamond Sword".toLowerCase(), "diam"));
    }

    @Test
    void 不相干的词不匹配() {
        assertFalse(PinInUtil.matches("钻石剑", "tgg"));
        assertFalse(PinInUtil.matches("diamond sword", "pickaxe"));
    }

    @Test
    void 空文本不匹配非空搜索词() {
        assertFalse(PinInUtil.matches("", "a"));
        assertFalse(PinInUtil.matches(null, "a"));
    }
}
