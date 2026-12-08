# 九号调试 2.9.3（内部版本 75）

## 关键修复：MCU 刷写改用售后 App 的 motor 传输方式

云端配置证实这台车（`2HDEJ2621J1508`，bleId 4101，`model=motor`，配置包
`1787988301179_steeldust_d3x_as.zip`）走的是 **motor 分支**：

```js
translate_mode: strategy.trans_mode ?? (isMotor() ? 2 : 1)   // → 2
```

`translate_mode=2` 不是 128 字节平铺，而是 **4096 字节分块**：

```text
[块号 u16 LE][数据 ≤4096][~sum16 LE]   再切成 128 字节子包
子包序号每块从 0 重新计数；块内非末包不等应答，末包等 ACK
```

之前一直按平铺发送，设备照单全收后 CRC 必然对不上（`status=3/8` 就是这个原因），
不是哈希或补和宽度的问题。

现在 MCU 刷写按 `trans_mode=2` → `trans_mode=1` 顺序自动重试，CRC 先发 32 位
`~sum`、被拒再发 `sum`。

## 云端核对结果

- 官方镜像 `0655.bin`（60,720 B，头 `NY.0`）与我们本地 `0655_0655.bin`
  **字节完全一致**（sha256 `73f2ac7d842d4a45…`），说明镜像本身没问题。
- OTA 接口返回 `verifyCode`（本次 `42428295`）与镜像的任何校验和都无关，
  属于服务端任务凭证，非 SDK 路径不使用。
- 下载直链形如 `https://ota-bj.ninebot.com/blueEncrypt/MCU/<pn>/…/0655.bin`，
  路径里的 `blueEncrypt` 与 DIS 一致：镜像原样刷入，不需要额外解密。

## 云端配置（已缓存到 work/profiles/4101_14101）

| 部件 | 当前版本 | 可升级 | 备注 |
|---|---|---|---|
| MCU | 0610 | 0655 (firmwareId 21674)、0653 (18618) | `reset: true`，`trans_mode` 未声明 → 走 motor 默认 |
| DIS | 0151 | 0151 (36152)、0112 (32706) | 板 0x01 |
| TFT | 0156 | 0156 (37915)、014F (28664) | `trans_mode: 5` |
| ECU | 05ca | 05B8 (23757)、0597 (20212) | 板 0x09 |
| BFG | 0429 | 0420 (22391) | `reset: true` |

命令表默认值：`cmd_read=1, cmd_readACK=4, cmd_write=2, cmd_writeACK=5, cmd_writeNR=3`。
IAP 命令仍是 7/8/9/10；`rMcuV` 走 dis 索引 40（0x28），`rMcuPN` 走 mcu 索引 16（0x10）。

## 注意

- 若 CRC 仍然失败，说明该 bootloader 的块校验不是 `~sum16`，需要抓一次官方 App
  的真实包（可在 `ui/ble.html` 里对着块尾 2 字节比对）。
- 刷写中途不要断电；MCU 写坏只能拆机重烧。
