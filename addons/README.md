# 1.20.1 Forge 可选附属

- `magnet` 实现对可拾取的防损毁掉落物的磁铁适配，依赖随身仓库。
- `npcdrop` 提供 `/npcdrop` 和霁月千秋整合包的掉落适配，依赖 CustomNPCs。

两个目录均为独立模组的源码，和仓库本体分开打包。编译时使用 Java 17、Forge 47 的 SRG 编译类路径以及对应模组依赖。每个成品均需包含自己的 `resources/` 和 `manifest.mf`。

分发附属 jar 时，将本分支根目录的 `LICENSE` 放入 jar 的 `META-INF/LICENSE`，对应源码可从本分支获取。
