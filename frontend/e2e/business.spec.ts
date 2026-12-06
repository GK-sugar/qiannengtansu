import { expect, test } from '@playwright/test'

test.describe('core business smoke', () => {
  test('enterprise demo account logs in and reaches dashboard', async ({ page }) => {
    await page.goto('/login')
    const quick = page.locator('.quick-btn').filter({ hasText: /企业端|Enterprise/ }).first()
    await expect(quick).toBeVisible()
    await quick.click()

    await expect(page).toHaveURL(/\/enterprise\/dashboard/, { timeout: 20_000 })
    await expect(page.locator('body')).toContainText(/数据看板|Dashboard/)
  })
})
