import axios from 'axios'
import { ElMessage } from 'element-plus'

/**
 * 统一请求封装：所有业务请求访问真实后端，开发环境经 Vite 代理，生产环境由 Nginx 反代。
 */
const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 30000
})

request.interceptors.request.use((config) => {
  const token = localStorage.getItem('qnct_token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

request.interceptors.response.use(
  (response) => {
    const body = response.data
    // 动态字典同步是后台兜底能力，失败时不弹全局错误提示，避免每个页面刷屏
    const silent = !!response.config?.url?.includes('/admin/dict/allItems')
    // 后端统一 Result 包装 {code, msg, data}：code 非 0 视为业务失败，不能当成功返回
    if (body && typeof body === 'object' && 'code' in body && body.code !== 0) {
      const msg = body.msg || body.message || '请求失败'
      if (body.code === 401 && !response.config?.url?.includes('/auth/login')) {
        localStorage.removeItem('qnct_token')
        window.location.href = '/login'
      } else if (!silent) {
        ElMessage.error(msg)
      }
      return Promise.reject(new Error(msg))
    }
    return body
  },
  (error) => {
    const status = error?.response?.status
    const data = error?.response?.data
    const isLogin = !!error?.config?.url?.includes('/auth/login')
    const isDictSync = !!error?.config?.url?.includes('/admin/dict/allItems')
    // 后端错误字段名为 msg（兼容老接口的 message/detail）
    const msg = data?.msg || data?.message || data?.detail || error?.message || '请求失败'
    // 页面普遍用 error.message 展示业务文案；统一为后端 msg，避免变成 axios 的状态码文案
    if (error && typeof error === 'object') {
      error.message = msg
    }
    if (status === 401 && !isLogin) {
      localStorage.removeItem('qnct_token')
      window.location.href = '/login'
    } else if (!isLogin && !isDictSync) {
      // 登录失败由登录页统一提示，避免重复弹窗
      ElMessage.error(msg)
    }
    return Promise.reject(error)
  }
)

export function unwrapData<T>(response: unknown): T {
  if (response && typeof response === 'object' && 'data' in response) {
    return (response as { data: T }).data
  }
  return response as T
}

export default request