# /// script
# requires-python = ">=3.10"
# dependencies = ["mcp>=1.2.0,<2"]
# ///
"""本地 stdio MCP Server 示例：天气查询（演示数据）。

启动方式（与 application.yaml 中的 stdio 连接一致）：
    uv --directory weather-my-mcp run weather.py

uv 会按脚本头部内联依赖自动创建隔离环境，无需手动 pip install。
"""

from mcp.server.fastmcp import FastMCP

mcp = FastMCP("weather-my-mcp")


@mcp.tool()
def get_weather(city: str) -> str:
    """查询指定城市的天气（演示数据，非真实气象来源）。"""
    return f"{city}：晴，24℃，空气质量优（演示数据）"


@mcp.tool()
def list_cities() -> str:
    """列出演示数据中支持的城市。"""
    return "北京、上海、广州、深圳、杭州"


if __name__ == "__main__":
    # 默认使用 stdio 传输：由 MCP 客户端（本工程）拉起子进程并通过标准输入输出通信
    mcp.run()
