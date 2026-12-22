'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const core = require('../docs/core.js');

test('ingredient parser keeps nested commas and strips only recognized list headings', () => {
  const entries = core.parseIngredients('Ingredients: Chocolate (cocoa mass, sugar), wheat flour 20%, salt (2.5%)');
  assert.equal(entries.length, 3);
  assert.equal(entries[0].name, 'Chocolate (cocoa mass, sugar)');
  assert.equal(entries[1].name, 'wheat flour');
  assert.equal(entries[1].declaredPercent, 20);
  assert.equal(entries[1].percentSuffix, '20%');
  assert.equal(entries[2].declaredPercent, 2.5);
  assert.equal(entries[2].percentSuffix, '(2.5%)');
});

test('translated display retains source-declared percentages and separators', () => {
  const entries = core.parseIngredients('Zutaten: sugar (35%), wheat flour 20%; salt');
  assert.equal(core.formatTranslatedIngredients(entries, ['şeker', 'buğday unu', 'tuz']), 'şeker (35%), buğday unu 20%; tuz');
  assert.equal(entries[2].declaredPercent, null);
});

test('jar layers order measured percentages low-to-high and keep unknown amounts unknown', () => {
  const entries = core.parseIngredients('Sugar 20%, Wheat flour, Cocoa 5%, Salt');
  const layers = core.buildJarLayers(entries);
  assert.deepEqual(layers.map((layer) => layer.ingredient.name), ['Salt', 'Wheat flour', 'Cocoa', 'Sugar']);
  assert.equal(layers[0].hasDeclaredPercent, false);
  assert.equal(layers[1].hasDeclaredPercent, false);
  assert.equal(layers[2].ingredient.declaredPercent, 5);
  assert.equal(layers[3].ingredient.declaredPercent, 20);
  const heights = core.jarHeightFractions(layers);
  assert.ok(Math.abs(heights.reduce((sum, height) => sum + height, 0) - 1) < 1e-12);
  assert.equal(heights[2] / heights[3], 0.25);
});

test('jar material names match salt, yeast and rye flour ingredients', () => {
  assert.equal(core.classifyMaterial('tuz'), 'salt');
  assert.equal(core.classifyMaterial('maya'), 'yeast');
  assert.equal(core.classifyMaterial('çavdar_unu'), 'flour');
  assert.equal(core.classifyMaterial('Tam tahıllı çavdar unu'), 'flour');
  assert.equal(core.formatJarLabel('_çavdar_unu (29 g*)'), 'Çavdar unu (29 g*)');
});

test('product photos are limited to HTTPS Open Food Facts image hosts', () => {
  assert.equal(
    core.safeProductImageUrl('https://images.openfoodfacts.org/images/products/123/front_en.400.jpg'),
    'https://images.openfoodfacts.org/images/products/123/front_en.400.jpg'
  );
  assert.equal(core.safeProductImageUrl('https://static.openfoodfacts.org/images/products/123/front.jpg'), 'https://static.openfoodfacts.org/images/products/123/front.jpg');
  assert.equal(core.safeProductImageUrl('http://images.openfoodfacts.org/images/products/123/front.jpg'), null);
  assert.equal(core.safeProductImageUrl('https://images.openfoodfacts.org.attacker.test/front.jpg'), null);
  assert.equal(core.safeProductImageUrl('https://user@images.openfoodfacts.org/front.jpg'), null);
  assert.equal(core.safeProductImageUrl('not a URL'), null);
});

test('product photo candidates prefer front imagery, language variants and safe exact-barcode fallbacks', () => {
  const image = (name) => `https://images.openfoodfacts.org/images/products/123/${name}.jpg`;
  const front = image('front_en.400');
  const displayTr = image('front_tr.400');
  const displayFr = image('front_fr.400');
  const largeEn = image('front_en');
  const largeTr = image('front_tr');
  const size400 = image('front_en.200');
  const frontSmall = image('front_small');
  const selectedSmall = image('front_en.100');
  const thumb = image('front_en.50');
  const fallback = image('front');

  const candidates = core.selectProductPhotoUrls({
    image_front_url: front,
    image_front_small_url: frontSmall,
    image_url: fallback,
    selected_images: {
      front: {
        display: {
          fr: displayFr,
          tr: displayTr,
          en: front
        },
        large: { tr: largeTr, en: largeEn },
        400: { en: size400 },
        small: { en: selectedSmall },
        thumb: { en: thumb }
      },
      ingredients: { display: { en: image('ingredients_en.400') } }
    }
  });

  assert.deepEqual(candidates, [
    front, displayTr, displayFr, largeEn, largeTr, size400,
    selectedSmall, thumb, frontSmall, fallback
  ]);
});

test('photo candidate selection rejects unsafe URLs and handles missing product data', () => {
  assert.deepEqual(core.selectProductPhotoUrls(null), []);
  assert.deepEqual(core.selectProductPhotoUrls({
    image_front_url: 'https://attacker.test/front.jpg',
    selected_images: {
      front: {
        display: {
          en: 'http://images.openfoodfacts.org/front.jpg',
          tr: 'https://images.openfoodfacts.org/images/products/123/front_tr.400.jpg'
        }
      }
    }
  }), ['https://images.openfoodfacts.org/images/products/123/front_tr.400.jpg']);
});

test('all-unknown jar layers fill the full jar without inventing percentages', () => {
  const layers = core.buildJarLayers(core.parseIngredients('Flour, cocoa, salt'));
  const heights = core.jarHeightFractions(layers);
  assert.deepEqual(heights, [1 / 3, 1 / 3, 1 / 3]);
  assert.equal(heights.reduce((sum, height) => sum + height, 0), 1);
  assert.ok(layers.every((layer) => !layer.hasDeclaredPercent && layer.ingredient.declaredPercent == null));
});

test('source language detection distinguishes common label languages and uses OFF metadata', () => {
  assert.equal(core.detectSourceLanguage('Ingredients: sugar, salt, water', {}), 'en');
  assert.equal(core.detectSourceLanguage('Zutaten: Wasser, Zucker, Salz', {}), 'de');
  assert.equal(core.detectSourceLanguage('Açúcar, óleo, água', {}), 'pt');
  assert.equal(core.detectSourceLanguage('İçindekiler: şeker, su, tuz', {}), 'tr');
  assert.equal(core.detectSourceLanguage('Sugar, salt', { lc: 'fr' }), 'fr');
  assert.equal(core.detectSourceLanguage('Sugar, salt', { languages_tags: ['it:italian'] }), 'it');
});

test('manual product safeguards require exact barcode, a name, explicit food attestation, and a not-found result', () => {
  assert.equal(core.isValidBarcode('12345678'), true);
  assert.equal(core.isValidBarcode('1234567'), false);
  assert.equal(core.isValidBarcode('1234567X'), false);
  assert.equal(core.isValidManualProduct({
    barcode: '12345678', name: 'Yerel ürün', attestedFood: true, verified: false
  }, '12345678'), true);
  assert.equal(core.isValidManualProduct({
    barcode: '12345679', name: 'Başka ürün', attestedFood: true, verified: false
  }, '12345678'), false);
  assert.equal(core.isValidManualProduct({
    barcode: '12345678', name: ' ', attestedFood: true, verified: false
  }, '12345678'), false);
  assert.equal(core.isValidManualProduct({
    barcode: '12345678', name: 'Ürün', attestedFood: false, verified: false
  }, '12345678'), false);
  const validContext = {
    barcode: '12345678', activeBarcode: '12345678',
    activeLookup: { kind: 'not-found', barcode: '12345678' },
    productName: 'Yerel ürün', foodAttested: true, existingProduct: false
  };
  assert.equal(core.canCreateManualProduct(validContext), true);
  assert.equal(core.canCreateManualProduct({ ...validContext, activeLookup: { kind: 'online-food', barcode: '12345678' } }), false);
  assert.equal(core.canCreateManualProduct({ ...validContext, barcode: '87654321' }), false);
  assert.equal(core.canCreateManualProduct({ ...validContext, existingProduct: true }), false);
  assert.equal(core.canCreateManualProduct({ ...validContext, foodAttested: false }), false);
  assert.equal(core.canCreateManualProduct({ ...validContext, productName: '' }), false);
});

test('offline ingredient dictionary translates common terms without changing unknown terms', () => {
  const result = core.translateWithDictionary('Sugar, vegetable oil, cocoa butter, salt, Xylitol');
  assert.equal(result.text, 'şeker, bitkisel yağ, kakao yağı, tuz, Xylitol');
  assert.equal(result.replacements, 4);
});
