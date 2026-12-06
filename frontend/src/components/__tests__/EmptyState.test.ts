// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import EmptyState from '../EmptyState.vue'
import { setLocale } from '@/utils/i18n'

describe('EmptyState', () => {
  afterEach(() => setLocale('zh'))

  it('renders custom title and description', () => {
    const wrapper = mount(EmptyState, { props: { title: '没有任务', desc: '稍后再试' } })
    expect(wrapper.find('.empty-title').text()).toBe('没有任务')
    expect(wrapper.find('.empty-desc').text()).toBe('稍后再试')
  })

  it('falls back to localized defaults', () => {
    const zh = mount(EmptyState)
    expect(zh.find('.empty-title').text()).toBe('暂无数据')

    setLocale('en')
    const en = mount(EmptyState)
    expect(en.find('.empty-title').text()).toBe('No Data')
  })
})
