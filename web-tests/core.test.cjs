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

test('ingredient layers order measured percentages low-to-high and keep unknown amounts unknown', () => {
  const entries = core.parseIngredients('Sugar 20%, Wheat flour, Cocoa 5%, Salt');
  const layers = core.buildIngredientLayerFallback(entries);
  assert.deepEqual(layers.map((layer) => layer.ingredient.name), ['Salt', 'Wheat flour', 'Cocoa', 'Sugar']);
  assert.equal(layers[0].hasDeclaredPercent, false);
  assert.equal(layers[1].hasDeclaredPercent, false);
  assert.equal(layers[2].ingredient.declaredPercent, 5);
  assert.equal(layers[3].ingredient.declaredPercent, 20);
  const heights = core.ingredientLayerHeightFractions(layers);
  assert.ok(Math.abs(heights.reduce((sum, height) => sum + height, 0) - 1) < 1e-12);
  assert.equal(heights[2] / heights[3], 0.25);
});

test('ingredient composition layers preserve declared percentages and show unreported mass separately', () => {
  const entries = core.parseIngredients('Water, Sugar 20%, Cocoa 10%, Salt');
  const layers = core.buildIngredientCompositionLayers(entries);
  assert.deepEqual(layers.map((layer) => layer.ingredient.name), [
    'Yüzdesi belirtilmeyen içerikler', 'Cocoa', 'Sugar'
  ]);
  assert.deepEqual(layers.map((layer) => layer.sharePercent), [70, 10, 20]);
  assert.equal(layers[0].isRemainder, true);
  assert.deepEqual(layers[0].groupedIngredientNames, ['Water', 'Salt']);
  assert.deepEqual(core.ingredientCompositionHeightFractions(layers), [0.7, 0.1, 0.2]);
});

test('ingredient composition keeps unknown percentages illustrative and flags inconsistent totals', () => {
  const unknown = core.buildIngredientCompositionLayers(core.parseIngredients('Water, Sugar, Salt'));
  assert.deepEqual(unknown.map((layer) => layer.sharePercent), [100 / 3, 100 / 3, 100 / 3]);
  assert.ok(unknown.every((layer) => layer.isIllustrative));
  const inconsistent = core.buildIngredientCompositionLayers(core.parseIngredients('Sugar 70%, Cocoa 40%'));
  assert.equal(inconsistent.reduce((sum, layer) => sum + layer.sharePercent, 0), 100);
  assert.ok(inconsistent.every((layer) => layer.normalizedForDisplay));
});

test('Open Food Facts estimates attach to matching top-level ingredients while label percentages win', () => {
  const entries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Sugar, Wheat flour, Vegetable oils (palm, palm kernel), Hazelnut paste (10%), Milk powder'),
    [
      { text: 'Sugar', percent_estimate: 40 },
      { text: 'Wheat flour', percent_estimate: 30 },
      { text: 'Vegetable oils', percent_estimate: 12 },
      { text: 'Palm', percent_estimate: 7 },
      { text: 'Hazelnut paste', percent_estimate: 8 },
      { text: 'Milk powder', percent_estimate: 10 }
    ]
  );

  assert.deepEqual(entries.map((entry) => entry.openFoodFactsPercentEstimate), [40, 30, 12, 8, 10]);
  assert.equal(entries[3].declaredPercent, 10);
  assert.deepEqual(core.ingredientPercent(entries[3]), { value: 10, source: 'declared' });
  const layers = core.buildIngredientCompositionLayers(entries);
  assert.equal(layers.reduce((sum, layer) => sum + layer.sharePercent, 0), 100);
  assert.equal(layers.find((layer) => layer.ingredient.name === 'Milk powder').hasEstimatedPercent, true);
  assert.equal(layers.find((layer) => layer.ingredient.name === 'Hazelnut paste').hasDeclaredPercent, true);

  const localizedEntries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Sugar, Salt'),
    [{ text: 'Zucker', percent_estimate: 70 }, { text: 'Salz', percent_estimate: 30 }]
  );
  assert.deepEqual(localizedEntries.map((entry) => entry.openFoodFactsPercentEstimate), [70, 30]);
});

test('Open Food Facts estimates leave unmatched ingredients in the unmeasured remainder', () => {
  const entries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Sugar, Flour, Salt'),
    [{ text: 'Sugar', percent_estimate: 50 }, { text: 'Flour', percent_estimate: 30 }]
  );
  const layers = core.buildIngredientCompositionLayers(entries);
  assert.deepEqual(layers.map((layer) => layer.ingredient.name), [
    'Yüzdesi belirtilmeyen içerikler', 'Flour', 'Sugar'
  ]);
  assert.deepEqual(layers.map((layer) => layer.sharePercent), [20, 30, 50]);
  assert.deepEqual(layers[0].groupedIngredientNames, ['Salt']);

  const unmatched = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Sugar, Salt'),
    [{ text: 'Glucose syrup', percent_estimate: 25 }, { text: 'Salt', percent_estimate: 101 }]
  );
  assert.deepEqual(unmatched.map((entry) => entry.openFoodFactsPercentEstimate), [null, null]);
});

test('declared and estimated ingredient shares are normalized for display when their total conflicts', () => {
  const entries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Hazelnut paste (10%), Sugar, Flour'),
    [
      { text: 'Hazelnut paste', percent_estimate: 7 },
      { text: 'Sugar', percent_estimate: 60 },
      { text: 'Flour', percent_estimate: 40 }
    ]
  );
  const layers = core.buildIngredientCompositionLayers(entries);
  assert.ok(layers.every((layer) => layer.normalizedForDisplay));
  assert.equal(layers.reduce((sum, layer) => sum + layer.sharePercent, 0), 100);
  assert.equal(layers.find((layer) => layer.ingredient.name === 'Hazelnut paste').ingredient.declaredPercent, 10);
  assert.equal(layers.find((layer) => layer.ingredient.name === 'Sugar').ingredient.openFoodFactsPercentEstimate, 60);
  assert.equal(core.ingredientCompositionHeightFractions(layers).reduce((sum, value) => sum + value, 0), 1);
});

test('package quantity parser scales matching nutrition basis and rejects mass-volume conversion', () => {
  assert.deepEqual(core.parsePackageQuantity('2 x 150 g'), { amount: 300, unit: 'g' });
  assert.deepEqual(core.parsePackageQuantity('0,5 kg'), { amount: 500, unit: 'g' });
  assert.deepEqual(core.parsePackageQuantity('0.250 kg'), { amount: 250, unit: 'g' });
  assert.deepEqual(core.parsePackageQuantity('1.000 g'), { amount: 1000, unit: 'g' });
  assert.deepEqual(core.parsePackageQuantity('330 ml'), { amount: 330, unit: 'ml' });
  const totals = core.scaleNutrientsToPackage([
    { id: 'sugars', amount: 12, unit: 'g', basis: '100g' },
    { id: 'salt', amount: 0.8, unit: 'g', basis: '100g' },
    { id: 'energy', amount: 45, unit: 'kcal', basis: '100ml' }
  ], '200g');
  assert.deepEqual(totals.map((item) => item.packageAmount), [24, 1.6]);
  assert.deepEqual(core.scaleNutrientsToPackage([{ amount: 12, basis: '100g' }], '330ml'), []);
  const volumeTotals = core.scaleNutrientsToPackage([
    { id: 'sugars', amount: 10, unit: 'g', basis: '100ml' },
    { id: 'energy', amount: 45, unit: 'kcal', basis: '100g' }
  ], '2 x 250 ml');
  assert.deepEqual(volumeTotals.map((item) => item.packageAmount), [50]);
});

test('ingredient material names match salt, yeast and rye flour ingredients', () => {
  assert.equal(core.classifyMaterial('tuz'), 'salt');
  assert.equal(core.classifyMaterial('maya'), 'yeast');
  assert.equal(core.classifyMaterial('çavdar_unu'), 'flour');
  assert.equal(core.classifyMaterial('Tam tahıllı çavdar unu'), 'flour');
  assert.equal(core.formatLayerLabel('_çavdar_unu (29 g*)'), 'Çavdar unu (29 g*)');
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

test('nutrition layers sort the lowest adult-reference share at the top and size reported layers', () => {
  const layers = core.buildNutritionLayers([
    { id: 'energy', label: 'Enerji', amount: 334, unit: 'kcal', basis: '100g', referencePercent: 16.7, order: 0 },
    { id: 'fat', label: 'Yağ', amount: 1.5, unit: 'g', basis: '100g', referencePercent: 1.5 / 70 * 100, order: 1 },
    { id: 'saturatedFat', label: 'Doymuş yağ', amount: 0.4, unit: 'g', basis: '100g', referencePercent: 2, order: 2 },
    { id: 'carbohydrates', label: 'Karbonhidrat', amount: 62, unit: 'g', basis: '100g', referencePercent: 62 / 260 * 100, order: 3 },
    { id: 'sugars', label: 'Şekerler', amount: 1, unit: 'g', basis: '100g', referencePercent: 1 / 90 * 100, order: 4 },
    { id: 'proteins', label: 'Protein', amount: 9, unit: 'g', basis: '100g', referencePercent: 18, order: 5 },
    { id: 'salt', label: 'Tuz', amount: 1, unit: 'g', basis: '100g', referencePercent: 1 / 6 * 100, order: 6 },
    { id: 'missing', label: 'Eksik', amount: null, unit: 'g', basis: '100g', referencePercent: null, order: 7 }
  ]);

  assert.deepEqual(layers.map((layer) => layer.id), [
    'sugars', 'saturatedFat', 'fat', 'salt', 'energy', 'proteins', 'carbohydrates'
  ]);
  const heights = core.nutritionLayerHeightFractions(layers);
  assert.equal(heights.length, 7);
  assert.ok(Math.abs(heights.reduce((sum, height) => sum + height, 0) - 1) < 1e-12);
  assert.ok(heights[0] >= 0.11);
  assert.ok(heights[0] < heights[heights.length - 1]);
});

test('all-zero nutrition layers remain visible with equal illustrative heights', () => {
  const layers = core.buildNutritionLayers([
    { id: 'fat', label: 'Yağ', amount: 0, unit: 'g', basis: '100g', referencePercent: 0, order: 1 },
    { id: 'sugars', label: 'Şekerler', amount: 0, unit: 'g', basis: '100g', referencePercent: 0, order: 4 }
  ]);
  assert.deepEqual(core.nutritionLayerHeightFractions(layers), [0.5, 0.5]);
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

test('all-unknown ingredient layers fill the package without inventing percentages', () => {
  const layers = core.buildIngredientLayerFallback(core.parseIngredients('Flour, cocoa, salt'));
  const heights = core.ingredientLayerHeightFractions(layers);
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
