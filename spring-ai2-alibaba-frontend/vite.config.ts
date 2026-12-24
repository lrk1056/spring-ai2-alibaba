import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

/**
 * 开发环境接口代理：/api/classN 对应第 N 课的后端项目，端口与课程编号一致。
 * 这样接口地址与页面路由（/class1 ~ /class12）能一一对上，排查时不用再记 /api/chat 这种别名。
 *
 * 课程 8 有三个后端工程，用 /api/class8/{server|client|invoke} 区分。
 * 键必须与 .env.development 中的 VITE_API_* 保持一致。
 */
const backends: Record<string, number> = {
  // 注册时会按前缀长度倒序，class10 一定先于 class1 命中
  '/api/class8/server': 8088,
  '/api/class8/client': 8089,
  '/api/class8/invoke': 8090,

  '/api/class1': 8081,
  '/api/class2': 8082,
  '/api/class3': 8083,
  '/api/class4': 8084,
  '/api/class5': 8085,
  '/api/class6': 8086,
  '/api/class7': 8087,
  '/api/class9': 8091,
  '/api/class10': 8092,
  '/api/class11': 8093,
  '/api/class12': 8094,
  '/api/class13': 8095,
  '/api/class14': 8096,
  '/api/class15': 8097,
  '/api/class16': 8098,
  '/api/class17': 8099,
  '/api/class18': 8100,
  '/api/class19': 8101,
  '/api/class20': 8102,
  '/api/class21': 8103,
  '/api/class22': 8104
}

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: Object.fromEntries(
      // 按前缀长度倒序注册：/api/class10 必须先于 /api/class1 命中，否则会被 class1 抢走
      Object.entries(backends)
        .sort(([a], [b]) => b.length - a.length)
        .map(([prefix, port]) => [
        prefix,
        {
          target: `http://localhost:${port}`,
          changeOrigin: true,
          // 去掉 /api/classN 前缀，后端仍收到 /chat/sync 这类原始路径
          rewrite: (path: string) => path.slice(prefix.length) || '/'
        }
      ])
    )
  }
})
