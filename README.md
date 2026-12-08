# AgentBridge（OpenComputers 无线接口卡）

给 [OpenComputers](https://github.com/GTNewHorizons/OpenComputers) 电脑插一块「无线接口卡」，
外部 agent 就能通过本机 HTTP 接口像玩家一样看屏幕、敲键盘，并远程重启/开关机。

- 物品：`agentbridge:agent_card`（tier 1，OC CARD 卡槽）
- 每张卡独立 `card id` + `card token`（NBT 保存，重启不丢）
- 本机 HTTP（默认 `127.0.0.1:25800`，token 鉴权）：`/cards`、`/screen`、`/paste`、`/type`、`/keys`、`/reboot`、`/shutdown`、`/poweron`
- 读屏基于 `li.cil.oc.api.internal.TextBuffer`；输入直接向 OC machine 投递键盘信号；电源管理反射调用 machine `start/stop`

## 快速开始

1. 把 jar 放进**服务端**和**客户端** `mods`，重启
2. 游戏内 `/give <玩家> agentbridge:agent_card`，插进 OC 电脑卡槽
3. `config/agentbridge.cfg` 里有管理员 token；物品 tooltip（Shift）有单卡 token
4. `curl -H "Authorization: Bearer <token>" http://127.0.0.1:25800/cards`

完整接口、组合键、排错见 [docs/USAGE.md](docs/USAGE.md)。

## 构建

需要 GTNH 开发环境（RetroFuturaGradle）：

```
cd agentbridge-mod
./gradlew build -x test
# build/libs/agentbridge-*.jar
```

## 兼容性

- Minecraft 1.7.10 / GTNH 2.9.x
- OpenComputers 1.12.71-GTNH
- 绑定 OC 内部行为（machine 信号、屏幕组件），升级 OC 后需回归测试

## License

GPL-3.0，见 [LICENSE.txt](LICENSE.txt)。
