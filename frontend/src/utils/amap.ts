/**
 * 高德 JSAPI 2.0 依赖 eval / blob worker，与最小权限 CSP 不兼容。
 * 默认关闭；仅当部署方显式开启并同步放宽 nginx CSP 时才加载。
 */
export function amapJsapiEnabled(key?: string | null, enabledFlag?: string | null): boolean {
  return Boolean(key && key.trim()) && enabledFlag === 'true'
}
