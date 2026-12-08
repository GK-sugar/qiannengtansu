export interface ActivityProductRef {
  productId?: number | string | null
}

/**
 * 从当期活动数据中选出可用于核算/下载的产品：
 * 当前产品有数据则保留；否则返回第一个有数据的产品；当期无任何产品归属时返回 null。
 */
export function pickProductWithActivity(rows: ActivityProductRef[], currentId?: number | null): number | null {
  const ids = [...new Set(rows
    .map((row) => Number(row.productId))
    .filter((id) => Number.isFinite(id) && id > 0))]
  if (!ids.length) return null
  const current = currentId == null ? null : Number(currentId)
  if (current != null && ids.includes(current)) return current
  return ids[0]
}
