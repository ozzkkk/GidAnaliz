'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const site = path.join(__dirname, '..', 'docs');

test('product ingredient and nutrition details are rendered as text lists and summaries only', () => {
  const html = fs.readFileSync(path.join(site, 'index.html'), 'utf8');
  const app = fs.readFileSync(path.join(site, 'app.js'), 'utf8');
  const core = fs.readFileSync(path.join(site, 'core.js'), 'utf8');
  const styles = fs.readFileSync(path.join(site, 'styles.css'), 'utf8');

  assert.match(html, /id="ingredient-composition-section"/);
  assert.match(html, /id="ingredient-composition-list"/);
  assert.match(html, /id="ingredient-composition-note"/);
  assert.match(html, /id="ingredient-quantity-note"/);
  assert.match(html, /id="nutrition-list"/);
  assert.match(html, /id="nutrition-package-note"/);
  assert.doesNotMatch(html, /<canvas\b|<img\b|product-image-panel|package-stage|nutrition-package-canvas|ingredient-package-canvas/i);

  assert.match(app, /function renderIngredientTextSummary\(/);
  assert.match(app, /function renderNutritionPackageNote\(/);
  assert.match(app, /core\.buildIngredientTextSummary\(/);
  assert.match(app, /core\.buildDeclaredIngredientPackageSummary\(/);
  assert.match(app, /Open Food Facts tahmini: ≈/);
  assert.match(app, /tuz değeri, eklenmiş tuzun gramajını tek başına kanıtlamaz/);
  assert.doesNotMatch(app, /getContext\(['"]2d|drawGlassVessel|renderProductPhoto|nutrition-crystal-texture|image_front_url/);

  assert.match(core, /function buildIngredientTextSummary\(/);
  assert.match(core, /function buildDeclaredIngredientPackageSummary\(/);
  assert.match(core, /yüzdeler %100/);
  assert.doesNotMatch(core, /buildNutritionLayers|ingredientCompositionHeightFractions|selectProductPhotoUrls|drawMaterialTexture/);
  assert.match(styles, /\.ingredient-composition-list/);
  assert.match(styles, /\.summary-note/);
  assert.doesNotMatch(styles, /\.package-stage|\.product-image-stage|\.product-visuals/);
});

test('web product lookup requests no image fields for the text-only results', () => {
  const app = fs.readFileSync(path.join(site, 'app.js'), 'utf8');
  const fields = app.match(/const API_FIELDS = \[([\s\S]*?)\]\.join\(/);
  assert.ok(fields);
  assert.match(fields[1], /ingredients_text|nutriments/);
  assert.doesNotMatch(fields[1], /image_front_url|image_url|selected_images/);
});
