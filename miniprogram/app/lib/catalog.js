const api = require('./api')
const phases = { FULL: '全款', DEPOSIT: '定金', BALANCE: '尾款' }
const ended = new Set(['下架', '已下架', '仅展示', '展示', '展示页', '已结束', '预约已结束', '已截团', '截团'])
const kinds = ['上新', '再贩', '现货', '尾款']
const filterKeys = ['shop', 'color', 'style', 'form']
const emptyFilters = { shop: '', color: '', style: '', form: '' }

function eventKind(event) {
  if (event.kind === '尾款') return '尾款'
  const state = (event.state || '').trim()
  const main = state.split(/[（(]/)[0]
  const spot = /现货|余量|跑单|掉落/.test(main) || state.includes('当前页面现货')
  const negative = /非现货|不是现货|无现货|现货已售罄|现货售罄|暂无现货|现货结束|已转预约|转为预约/
  return spot && !negative.test(state) && !/历史现货|原为现货|曾经现货|旧现货|预约中|定金预约|预热|待开售/.test(main)
    ? '现货' : event.kind
}

function eventLabel(event) {
  const kind = eventKind(event)
  return kind === '现货' && (event.kind === '再贩' || /再贩/.test(event.title) && !/非再贩/.test(event.title))
    ? '现货 · 再贩' : kind
}

function eventTime(event) {
  if (event.date && event.date.trim() && !/^(未知|日期未知|未提供)$/.test(event.date.trim())) return event.date
  return event.captured ? '采集 ' + event.captured : '日期未提供'
}

function visible(product, event) {
  return !!product && !ended.has((event.state || '').trim())
    && (!product.listing || product.listing.status === 'ACTIVE')
    && product.pricePhase !== 'PLACEHOLDER' && (event.kind === '尾款' || product.pricePhase !== 'BALANCE')
}

function mainImages(product) {
  return product.images.filter((image) => image.role === 'main').sort((a, b) => a.order - b.order)
}

function compact(product) {
  const facets = new Map()
  for (const sku of product.skus) {
    const row = [sku.color || '', (sku.styleFacts || []).map((fact) => fact.value), sku.form || '']
    const key = JSON.stringify(row)
    if (!facets.has(key)) facets.set(key, [...row, (sku.photoPaths || [])[0] || '', sku.id])
  }
  return { id: product.id, title: product.title, listing: product.listing, pricePhase: product.pricePhase,
    cover: (mainImages(product)[0] || {}).path || '', facets: Array.from(facets.values()) }
}

function model(snapshot) {
  const shops = new Map(snapshot.shops.map((shop) => [shop.id, shop.name]))
  const products = new Map(snapshot.products.map((product) => [product.id, product]))
  const events = snapshot.events.slice().sort((a, b) => (b.captured || '').localeCompare(a.captured || '') || a.id.localeCompare(b.id))
  return { shops, products, events }
}

function colorFamily(color) {
  if (!color || color.length > 32 || /颈饰|头饰|发|衣|裙|袖|袜|帽|吊坠|尺码|款|套|胸针|戒指|项链|元|定金|尾款/.test(color)) return ''
  const token = color.match(/[黑墨白粉红绯蓝绿紫黄金棕咖褐灰银]|生成|米色|奶油|翡翠|赤雾/)
  if (!token) return ''
  const groups = { 墨: '黑', 生成: '白', 米色: '白', 奶油: '白', 绯: '红', 赤雾: '红', 翡翠: '绿',
    黄: '黄与金', 金: '黄与金', 咖: '棕', 褐: '棕', 灰: '灰与银', 银: '灰与银' }
  return groups[token[0]] || token[0]
}

function styleName(raw) {
  const value = raw.trim().replace(/洛丽塔$/, '').trim().replace(/风格$|[风系]$/, '').trim()
  const aliases = { classic: '古典', cla: '古典', sweet: '甜美', gothic: '哥特', goth: '哥特', 中式: '中华' }
  const name = aliases[value.toLowerCase()] || value
  return /^(古典|甜美|哥特|中华|海军|田园|维多利亚|宫廷|复古|学院|军装|和风|蒸汽朋克|朋克|修女|暗黑|巴洛克|洛可可)$/.test(name) ? name : ''
}

function selections(data, kind, query) {
  const matches = []
  const needle = query.trim().toLowerCase()
  for (const event of data.events) {
    if (eventKind(event) !== kind) continue
    const shop = data.shops.get(event.shopId) || event.shopId
    const products = event.productIds.map((id) => data.products.get(id)).filter((p) => visible(p, event))
    const title = [event.title, event.subtitle, shop, ...products.map((p) => p.title)].join(' ')
    if (!title.toLowerCase().includes(needle)) continue
    for (const product of products) {
      for (const [color, styles, form, photo, sku] of product.facets) {
        matches.push({ event, product, shop, color: colorFamily(color), style: styles.map(styleName), form, photo, sku })
      }
    }
  }
  return matches
}

function matchesFilters(row, filters, except) {
  return filterKeys.every((key) => {
    if (key === except || !filters[key]) return true
    if (key === 'shop') return row.event.shopId === filters.shop
    if (key === 'style') return row.style.includes(filters.style)
    return row[key] === filters[key]
  })
}

function feedView(data, kind, query, filters) {
  const rows = selections(data, kind, query)
  const seen = new Set()
  const cards = []
  for (const row of rows) {
    if (seen.has(row.event.id) || !matchesFilters(row, filters)) continue
    seen.add(row.event.id)
    cards.push({ id: row.event.id, productId: row.product.id, sku: row.sku || '', title: row.event.title, shop: row.shop,
      label: eventLabel(row.event), time: eventTime(row.event), cover: api.imageUrl(row.photo || row.product.cover) })
  }
  const options = {}
  for (const key of filterKeys) {
    const candidates = new Set()
    for (const row of rows.filter((item) => matchesFilters(item, filters, key))) {
      if (key === 'shop') candidates.add(row.event.shopId)
      else if (key === 'style') row.style.filter(Boolean).forEach((style) => candidates.add(style))
      else if (row[key]) candidates.add(row[key])
    }
    if (filters[key]) candidates.add(filters[key])
    options[key] = Array.from(candidates).map((value) => ({ value, label: key === 'shop' ? data.shops.get(value) || value : value }))
      .sort((a, b) => a.label.localeCompare(b.label))
  }
  return { cards, options }
}

module.exports = { kinds, emptyFilters, phases, eventLabel, eventTime, visible, mainImages, compact, model, feedView }
