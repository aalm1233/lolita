const { phases, mainImages } = require('./catalog')
const { imageUrl } = require('./api')

function batch(sku) {
  const properties = { ...sku.props, ...sku.rawProperties }
  const explicit = Object.entries(properties).find(([key, value]) => /批次|波次/.test(key) && value)
  if (explicit) return explicit[1]
  const match = [sku.variantId, ...Object.values(properties)].join(' ').match(/第[一二三四五六七八九十0-9]+批?\d{2,4}年\d{1,2}月尾款/)
  return match ? match[0] : ''
}

function productView(product, event, selection = {}) {
  const rawPart = new Map()
  for (const sku of product.skus) {
    for (const part of sku.parts || []) rawPart.set(part.key, part.name)
  }
  const parts = Array.from(rawPart, ([value, label]) => ({ value, label }))
  const chosenSku = product.skus.find((sku) => sku.id === selection.sku)
  const part = parts.find((option) => option.value === selection.part)
    || parts.find((option) => (chosenSku && chosenSku.parts || []).some((item) => item.key === option.value)) || parts[0]
  let rows = product.skus.filter((sku) => !part || (sku.parts || []).some((item) => item.key === part.value)).map((sku) => {
    const component = part && (sku.parts || []).find((item) => item.key === part.value)
    return { sku, component, color: component && component.color || sku.color || '',
      size: component && component.size || sku.size || '', batch: batch(sku) }
  })
  const defaults = rows.find((row) => row.sku === chosenSku)
  const groups = []
  const chosen = { part: part && part.value || '' }
  if (parts.length > 1) groups.push({ key: 'part', title: '单品', options: parts, value: chosen.part })

  for (const [key, title] of [['color', '颜色'], ['size', '尺码'], ['batch', '批次']]) {
    const values = Array.from(new Set(rows.map((row) => row[key])))
    const desired = selection[key] === undefined && defaults ? defaults[key] : selection[key]
    const value = values.includes(desired) ? desired : values[0] || ''
    chosen[key] = value
    if (values.some(Boolean)) {
      groups.push({ key, title, value, options: values.map((item) => ({ value: item, label: item || '未提供' })) })
    }
    rows = rows.filter((row) => row[key] === value)
  }
  const selected = rows.find((row) => row.sku === chosenSku) || rows[0]
  const sku = selected && selected.sku
  chosen.sku = sku && sku.id || ''
  if (rows.length > 1) {
    groups.push({ key: 'sku', title: '规格', value: chosen.sku, options: rows.map((row, index) => ({
      value: row.sku.id, label: row.sku.variantId || row.sku.content || String(index + 1),
    })) })
  }
  const availablePhotos = new Set(product.images.map((image) => image.path))
  const exact = (sku && sku.photoPaths || []).filter((path) => availablePhotos.has(path))
  const fallback = mainImages(product).map((image) => image.path)
  const paths = Array.from(new Set([...exact, ...fallback])).filter((path) => imageUrl(path))
  const pictures = paths.map((path) => ({ path, thumb: imageUrl(path), original: imageUrl(path, 'original') }))
  const selectedMaterials = (product.materials || []).filter((material) => !part || material.partKey === part.value)
  const materials = selectedMaterials.map((material) => {
    const sizeTable = material.sizeTable
    return { ...material,
      sizeHeader: sizeTable ? sizeTable.columns.join(' / ') : '',
      sizeRows: sizeTable ? sizeTable.rows.map((row) => ({ size: row.size, values: row.values.join(' / ') })) : [],
      pictures: (material.detailPaths || []).filter((path) => availablePhotos.has(path))
        .map((path) => ({ path, thumb: imageUrl(path), original: imageUrl(path, 'original') })).filter((photo) => photo.thumb),
    }
  })
  const price = sku && sku.price
  const phase = phases[product.pricePhase] || '价格阶段未知'
  const priceLabel = typeof price === 'string' && /^\d+(?:\.\d+)?$/.test(price) ? '¥' + price + ' · ' + phase : '报价未确认 · ' + phase
  const combined = sku && (sku.notSoldAlone || (sku.parts || []).length > 1)
  const specs = sku ? Object.entries(sku.props || {}).filter(([key, value]) => key && typeof value === 'string' && value)
    .map(([key, value]) => ({ key, value })) : []

  return { groups, selection: chosen, pictures, materials, specs, priceLabel: priceLabel + (combined ? ' · 含组合价' : ''),
    name: part && part.label || product.title, reference: paths.length > 0 && !exact.length && parts.length > 1,
    series: product.title, note: event.priceNote || '', tail: event.kind === '尾款' }
}

module.exports = { productView }
