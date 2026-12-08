# Agent Bridge（agentbridge）v1.0.0

给 OpenComputers 电脑插一块「无线接口卡」，外部 agent 通过本机 HTTP 接口像玩家一样看终端、敲键盘，并能远程重启/开关机。

## 物品

- `agentbridge:agent_card`（Agent 无线接口卡）
- 获取：创造模式「杂项」物品栏，或 `/give <玩家> agentbridge:agent_card`
- 用法：插进 OC 电脑 / 机器人的卡槽（CARD 槽）

## 安装

1. 把 `agentbridge-1.0.0.jar` 放进 **服务端** 和 **客户端** 的 `mods` 目录（双端都要，物品才有模型/名称）
2. 重启服务端
3. 首次启动生成 `config/agentbridge.cfg`：

```
http {
    port=25800
    bind=127.0.0.1
}
auth {
    token=<自动生成的 token>
}
```

token 也会显示在物品 tooltip 上。

## HTTP 接口

所有请求都要带 token：`Authorization: Bearer <token>`（或 `X-Agent-Token: <token>`，或 `?token=`）。

| 接口 | 说明 |
|---|---|
| `GET /` | 版本 + 可用接口列表 |
| `GET /cards` | 所有已插卡的机子（id/类型/坐标/运行状态） |
| `GET /cards/<id>` | 单卡状态（机器运行、组件列表、终端缓冲区） |
| `POST /cards/<id>/reboot` | 重启机箱（stop → 20 tick 后 start） |
| `POST /cards/<id>/shutdown` | 关机 |
| `POST /cards/<id>/poweron` | 开机 |
| `GET /cards/<id>/screen` | 读终端：width/height/lines |
| `POST /cards/<id>/paste` | `{"text":"ls\n"}` 粘贴文本并回车 |
| `POST /cards/<id>/type` | `{"text":"ls\n"}` 逐键输入 |
| `POST /cards/<id>/keys` | `{"keys":[{"char":"a","code":0,"down":true}]}` 原始按键 |

### 示例

```bash
TOKEN=$(sed -n 's/.*token *= *//p' config/agentbridge.cfg)
BASE=http://127.0.0.1:25800

curl -s -H "Authorization: Bearer $TOKEN" $BASE/cards
ID=...            # 从 /cards 里取

curl -s -H "Authorization: Bearer $TOKEN" $BASE/cards/$ID/screen
curl -s -X POST -H "Authorization: Bearer $TOKEN" \
     -d '{"text":"ls\n"}' $BASE/cards/$ID/paste
curl -s -X POST -H "Authorization: Bearer $TOKEN" $BASE/cards/$ID/reboot
```

## 实现说明

- 卡在电脑里表现为 OC 组件 `component.agent`；Lua 里 `component.agent.probe()` 可看当前识别到的终端缓冲区
- 终端读写走 `li.cil.oc.api.internal.TextBuffer`（读屏 `get/getWidth/getHeight`，输入 `keyDown/keyUp/clipboard`），和玩家 GUI 同一套 API
- 机箱电源管理走 OC machine 的 `start()/stop()/isRunning()`（通过反射调用内部实现，OC 升级时需回归测试）
- 终端缓冲区定位：优先 host 自身 → host 的已安装组件（GPU/屏幕/终端服务器）→ 反射扫描；`screen` 返回 `no_terminal` 时会附 `probe` 诊断信息

## 已知限制（v1）

- 电脑需要有 GPU/屏幕缓冲区才读得到屏幕；无 GPU 的机子 `screen` 会返回 `no_terminal` + probe
- `type` 的逐键输入 code=0，个别程序可能更依赖真实键码；优先用 `paste`
- 只监听本机（127.0.0.1）且需要 token；不要随意改成 0.0.0.0
- 绑定 OC 1.12.71-GTNH 内部方法名；OC 升级后需回归测试重启/开关机

## 构建

```
cd /data/Minecraft/gtnh-2.9.0-work/work/agentbridge-mod
./gradlew build -x test
# 产物：build/libs/agentbridge-1.0.0.jar
```
