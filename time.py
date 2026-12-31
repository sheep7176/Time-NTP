# Copyright (c) 2026 sheep7176
# SPDX-License-Identifier: MIT
# This project is licensed under the MIT License (see LICENSE file for details).

import ntplib
import time
import threading
from datetime import datetime
import tkinter as tk

# 备用 NTP 服务器列表
NTP_SERVERS = [
    'ntp.aliyun.com',          # 首选，国内最稳定
    'ntp.tencent.com',         # 备用，腾讯云
    'ntp.myhuaweicloud.com',   # 备用，华为云
    'cn.pool.ntp.org',         # 备用，NTP Pool 国内节点
    # 如果仍想保留计量院，可放最后，但不建议作为主力
    'ntp1.nim.ac.cn',
]
SYNC_INTERVAL = 300  # 每 300 秒（5分钟）重新同步一次
UPDATE_MS = 15       # 界面每 15 毫秒刷新一次

base_ntp_time = None     # 同步得到的基准 Unix 时间戳
base_monotonic = None    # 同步时刻的单调时钟值
sync_server = "同步中..."
lock = threading.Lock()


def sync_ntp():
    """后台线程：向 NTP 服务器同步时间"""
    global base_ntp_time, base_monotonic, sync_server
    client = ntplib.NTPClient()

    for server in NTP_SERVERS:
        try:
            response = client.request(server, version=3, timeout=3)
            # offset = 服务器时间 - 本地系统时间
            ntp_now = time.time() + response.offset
            mono_now = time.monotonic()

            with lock:
                base_ntp_time = ntp_now
                base_monotonic = mono_now
                sync_server = server
            return True
        except Exception as e:
            print(f"同步失败 {server}: {e}")
            continue

    with lock:
        sync_server = "同步失败，重试中..."
    return False


def sync_loop():
    """持续后台同步"""
    while True:
        ok = sync_ntp()
        if not ok:
            time.sleep(5)      # 失败后 5 秒快速重试
        else:
            time.sleep(SYNC_INTERVAL)


def update_clock(label_time, label_status):
    """主线程定时刷新界面"""
    with lock:
        ntp_t = base_ntp_time
        mono_t = base_monotonic
        server = sync_server

    if ntp_t is not None:
        # 用单调时钟推算当前精确时间，避免系统时间被修改导致跳变
        now = ntp_t + (time.monotonic() - mono_t)
        dt = datetime.fromtimestamp(now)
        # 精确到毫秒（3位小数）
        time_str = dt.strftime('%Y-%m-%d %H:%M:%S.%f')[:-3]
    else:
        time_str = "--:--:--.---"

    label_time.config(text=time_str)
    label_status.config(text=f"NTP 源: {server}")

    # 15毫秒后再次刷新
    label_time.after(UPDATE_MS, update_clock, label_time, label_status)


def main():
    root = tk.Tk()
    root.title("NTP 实时时钟")
    root.geometry("460x150")
    root.resizable(False, False)

    # 窗口置顶，方便一直看
    root.attributes('-topmost', True)

    label_time = tk.Label(root, text="--:--:--.---", font=("Consolas", 26, "bold"))
    label_time.pack(pady=(25, 5))

    label_status = tk.Label(root, text="正在同步 NTP...", font=("Microsoft YaHei", 10), fg="gray")
    label_status.pack()

    # 启动后台同步线程
    threading.Thread(target=sync_loop, daemon=True).start()

    # 启动界面刷新
    update_clock(label_time, label_status)

    root.mainloop()


if __name__ == "__main__":
    main()