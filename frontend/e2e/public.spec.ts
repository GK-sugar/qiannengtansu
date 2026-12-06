import { expect, test } from '@playwright/test'

test.describe('public pages smoke', () => {
  test('login page renders and language switch updates title', async ({ page }) => {
    await page.goto('/login')
    await expect(page.locator('.login-card')).toBeVisible()
    await expect(page).toHaveTitle(/黔能碳溯/)

    await page.evaluate(() => localStorage.setItem('qnct_locale', 'en'))
    await page.reload()
    await expect(page).toHaveTitle(/Qian-Neng Carbon Trace/)
    await expect(page.locator('html')).toHaveAttribute('lang', 'en')
  })

  test('register page exposes main landmark and application form', async ({ page }) => {
    await page.goto('/register')
    await expect(page.getByRole('main')).toBeVisible()
    await expect(page.getByRole('tab', { name: /注册申请|Registration/ })).toBeVisible()
  })

  test('CBAM certificate verification page renders', async ({ page }) => {
    await page.goto('/verify-cert')
    await expect(page.getByRole('main')).toBeVisible()
    await expect(page.locator('.vc-form button')).toBeVisible()
  })
})
