// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.core;

import me.towdium.pinin.PinIn;

/**
 * 拼音模糊匹配封装(基于 Towdium 的 PinIn, 即 NEI/JEI 中文搜索的同款引擎)。
 * 直接拿物品名/词条原文匹配, 不用预先生成拼音列, 支持中文、全拼、首字母缩写、中英混合。
 */
public final class PinInUtil {

    private PinInUtil() {}

    private static final PinIn PININ = new PinIn();

    /** 搜索跑在网络处理线程上, 而 PinIn 内部带缓存, 统一加锁串行化。 */
    public static synchronized boolean matches(String text, String search) {
        if (search == null || search.isEmpty()) return true;
        if (text == null || text.isEmpty()) return false;
        try {
            return PININ.contains(text.toLowerCase(), search.toLowerCase());
        } catch (Throwable t) {
            // 引擎异常兜底: 退回朴素子串匹配, 绝不让搜索把仓库搞得不可用
            return text.toLowerCase().contains(search.toLowerCase());
        }
    }
}
