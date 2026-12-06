"""Compact public reading views for Square clients."""
from functools import lru_cache
from io import BytesIO
import json


HIDDEN_SHOP_ID = 'pink-house'


def feed(db):
    def public_rows(table):
        shop_column = 'id' if table == 'shops' else 'shop_id'
        rows = db.execute(f'SELECT json FROM {table} WHERE {shop_column} <> ? ORDER BY id', (HIDDEN_SHOP_ID,))
        return (json.loads(row[0]) for row in rows)

    products = []
    for product in public_rows('products'):
        if product['pricePhase'] == 'PLACEHOLDER' or (product.get('listing') or {}).get('status', 'ACTIVE') != 'ACTIVE':
            continue
        covers = sorted((image for image in product['images'] if image['role'] == 'main'), key=lambda image: image['order'])
        cover = covers[0]['path'] if covers else ''
        facets = {}
        for sku in product['skus']:
            styles = tuple(sorted({fact['value'] for fact in sku.get('styleFacts', [])}))
            photo = next(iter(sku.get('photoPaths') or []), '')
            facets.setdefault((sku.get('color') or '', styles, sku['form']), (photo, sku['id']))
        products.append(dict(id=product['id'], title=product['title'], pricePhase=product['pricePhase'], cover=cover,
                             facets=[[color, styles, form, photo, sku_id]
                                     for (color, styles, form), (photo, sku_id) in facets.items()]))

    events = [{key: event.get(key) for key in ('id', 'shopId', 'title', 'subtitle', 'kind', 'state', 'date', 'captured', 'productIds')}
              for event in public_rows('events')]
    return dict(shops=list(public_rows('shops')), events=events, products=products)


def event_details(db, event_id):
    row = db.execute('SELECT events.json, shops.json AS shop FROM events JOIN shops ON shops.id = events.shop_id '
                     'WHERE events.id = ? AND events.shop_id <> ?', (event_id, HIDDEN_SHOP_ID)).fetchone()
    if row is None:
        return None
    event = json.loads(row[0])
    event['shopName'] = json.loads(row['shop'])['name']
    related = (json.loads(product[0]) for product in db.execute(
        'SELECT products.json FROM event_products JOIN products ON products.id = event_products.product_id WHERE event_id = ?', (event_id,)))
    allowed = {
        product['id']: product['title'] for product in related
        if (product.get('listing') or {}).get('status', 'ACTIVE') == 'ACTIVE'
        and product['pricePhase'] != 'PLACEHOLDER'
        and (event['kind'] == '尾款' or product['pricePhase'] != 'BALANCE')
    }
    event['productOptions'] = [dict(id=product_id, title=allowed[product_id])
                               for product_id in event['productIds'] if product_id in allowed]
    return event


@lru_cache(maxsize=24)
def share_image(thumbnail):
    """Fit the complete garment to WeChat's 5:4 message-card canvas."""
    from PIL import Image

    with Image.open(thumbnail) as source:
        image = source.convert('RGBA')
    image.thumbnail((694, 552), Image.Resampling.LANCZOS)
    canvas = Image.new('RGB', (750, 600), '#fbf4ef')
    offset = ((canvas.width - image.width) // 2, (canvas.height - image.height) // 2)
    canvas.paste(image, offset, image)
    result = BytesIO()
    canvas.save(result, 'JPEG', quality=88, optimize=True)
    return result.getvalue()
