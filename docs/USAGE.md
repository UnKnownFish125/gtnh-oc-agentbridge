# Agent Bridge（agentbridge）v1.0.0 完整使用手册

给 OpenComputers 电脑插一块「无线接口卡」，外部 agent 通过本机 HTTP 接口像玩家一样看屏幕、敲键盘，并能远程重启/开关机。贴图基于 OC 无线网卡 T2 重上色（青绿色）。

## 1. 物品与获取

- 物品：`agentbridge:agent_card`（Agent 无线接口卡，tier 1，OC CARD 卡槽）
- 获取：创造模式「杂项」栏，或 `/give <玩家> agentbridge:agent_card`
- 用法：插进 OC 电脑 / 机器人的卡槽
- 每张卡有独立 `card id` + `card token`，存于物品 NBT，重启服务器保持；按住 **Shift** 看 tooltip

## 2. 安装

1. `agentbridge-1.0.0.jar` 放进**服务端**和**客户端**的 `mods` 目录（双端都要，物品才有贴图/名称）
2. 重启服务端 / 客户端
3. 首次启动生成 `config/agentbridge.cfg`：

```
http {
    port=25800
    bind=127.0.0.1
}
auth {
    token=<自动生成的管理员 token>
}
```

## 3. 鉴权

| token | 权限 |
|---|---|
| 管理员 token（config 里） | 列出、操作**所有**卡 |
| 单卡 token（物品 tooltip / `/cards` 返回） | 只能操作**自己那张**卡 |

传递方式：`Authorization: Bearer <token>`，或 `X-Agent-Token: <管理员token>`，或 `X-Card-Token: <单卡token>`，或 `?token=`。

## 4. HTTP 接口

别名：`BASE=http://127.0.0.1:25800`，`ADMIN=<管理员token>`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/` | 版本与接口列表 |
| GET | `/cards` | 所有已注册的卡（id/token/类型/坐标/machine 状态/terminal） |
| GET | `/cards/<id>` | 单卡状态（machine 运行、组件列表、终端缓冲区） |
| GET | `/cards/<id>/screen` | 读屏：`width/height/lines[]` |
| POST | `/cards/<id>/paste` | 打字并回车，body `{"text":"ls"}` |
| POST | `/cards/<id>/type` | 仅打字（`\n` 自带才回车），body `{"text":"ls\n"}` |
| POST | `/cards/<id>/keys` | 原始按键/组合键，支持 `ctrl`/`shift`/`alt` 自动按住；`char` 可多字符（逐字符按下+抬起）。body `{"keys":[{"char":"c","code":46,"down":true,"ctrl":true}]}` |
| POST | `/cards/<id>/reboot` | 重启机箱：stop → 1s 后 start |
| POST | `/cards/<id>/shutdown` | 关机 |
| POST | `/cards/<id>/poweron` | 开机 |

### 按键 / 组合键（/keys）

扫描码（OC/GLFW）：`lcontrol=29`、`lshift=42`、`lalt=56`、`c=46`、`s=31`、`w=17`、`a=30`、`d=32`、`q=16`、`e=18`、`enter=28`、`backspace=14`、`tab=15`、`esc=1`

两种写法，效果相同：

```bash
# 1) 原始序列：先按 lcontrol，再按 c（Ctrl+C 停止程序）
curl -s -X POST -H "Authorization: Bearer $ADMIN" -H "Content-Type: application/json" \
  -d '{"keys":[{"char":"\u0000","code":29,"down":true},
               {"char":"\u0003","code":46,"down":true},
               {"char":"\u0003","code":46,"down":false},
               {"char":"\u0000","code":29,"down":false}]}' \
  "$BASE/cards/$ID/keys"

# 2) 自动组合键：ctrl:true 会临时按住 lcontrol，发完自动松开
#    Ctrl+S 保存 edit、Ctrl+W 关闭编辑器、Ctrl+C 停止程序
curl -s -X POST -H "Authorization: Bearer $ADMIN" -H "Content-Type: application/json" \
  -d '{"keys":[{"char":"c","code":46,"down":true,"ctrl":true}]}' \
  "$BASE/cards/$ID/keys"
```

- `ctrl` / `shift` / `alt`：布尔值，为 true 时自动按下对应修饰键并在本次按键后释放（如果序列里已显式按下，则不会重复按）
- `char` 超过 1 个字符时：按字符串逐字符发送 key_down + key_up（`down` 字段忽略），用于直接打一句话
- `down` 默认 true；显式按键序列（写法 1）里记得成对发送 down/up

### 示例

```bash
ADMIN=$(sed -n 's/^ *S:token=//p' config/agentbridge.cfg)
BASE=http://127.0.0.1:25800

curl -s -H "Authorization: Bearer $ADMIN" $BASE/cards | python3 -m json.tool
ID=<从 /cards 里取>

curl -s -H "Authorization: Bearer $ADMIN" "$BASE/cards/$ID/screen" | python3 -m json.tool
curl -s -X POST -H "Authorization: Bearer $ADMIN" -H "Content-Type: application/json" \
     -d '{"text":"ls"}' "$BASE/cards/$ID/paste"
curl -s -X POST -H "Authorization: Bearer $ADMIN" "$BASE/cards/$ID/reboot"
```

## 5. 电脑内 Lua 组件

卡在 OC 里是 `component.agent`：

```lua
local a = component.agent
print(a.id())      -- 卡的 id
print(a.token())   -- 单卡 token
print(a.probe())   -- 终端缓冲区诊断（定位屏幕用）
```

## 6. 实现原理

- **读屏**：定位电脑连接的 Screen 方块（或 GPU/APU TextBuffer、TerminalServer），调用 `TextBuffer.get`
- **输入**：向 OC machine 直接投递 `key_down` 信号（带 keyboard 组件地址），等价玩家键盘事件；不依赖假玩家距离检查
- **电源**：反射调用 OC machine 的 `start()/stop()/isRunning()`
- **线程**：所有世界/OC 状态访问都在服务器线程执行，HTTP 线程排队等待（off-thread 访问区块会触发 Hodgepodge 崩溃）
- **持久化**：卡 id/token 通过 OC 组件 NBT 保存；组件节点重连（停机/开机）时重新注册

## 7. 排错

| 现象 | 处理 |
|---|---|
| `/cards` 为空 | 机器所在区块未加载（玩家离开/个人维度卸载）；等区块加载或让玩家靠近 |
| `screen` 返回 `no_terminal` | 电脑没有屏幕/GPU/终端服务器；把返回里的 `probe` 发我 |
| 401 | token 不对；管理员 token 在 config，单卡 token 在 tooltip 或 `/cards` |
| 打字没反应 | 机器必须 running；先用 `/poweron` 或游戏内开机 |
| 卡插不进 | 卡 tier=1，T1+ 机箱都可以；机箱类型不支持时看 OC 日志 |
| `Failed injecting component logic` | 已修复（v1 不再使用 SimpleComponent） |

## 8. 已知限制

- 机器所在区块必须加载
- 绑定 OC 1.12.71-GTNH 内部行为，OC 升级后需回归测试
- 仅监听 127.0.0.1 + token；不要随意改 0.0.0.0
- 屏幕文本读取为纯文本（暂不含颜色/光标）

## 9. 构建

```
cd agentbridge-mod
./gradlew build -x test
# 产物 build/libs/agentbridge-1.0.0.jar
```
