/* GıdAnaliz static web preview. No server-side code, account, or shared database. */
(() => {
  'use strict';

  const core = window.GidAnalizCore;
  const $ = (id) => document.getElementById(id);
  const STORAGE_SCOPE = window.location.pathname.replace(/\/index\.html$/i, '').replace(/\/+$/, '') || '/';
  const MANUAL_STORAGE_KEY = `gidanaliz.manual-products.v1:${STORAGE_SCOPE}`;
  const API_FIELDS = [
    'code', 'product_type', 'product_name', 'product_name_tr', 'brands', 'quantity',
    'categories', 'categories_tags', 'ingredients_text', 'ingredients_text_tr', 'ingredients',
    'ingredients_text_with_allergens', 'allergens', 'allergens_tags', 'allergens_hierarchy',
    'nutriments', 'lc', 'lang', 'languages_tags',
    'image_front_url', 'image_front_small_url', 'image_url', 'selected_images'
  ].join(',');
  const TRANSLATION_PRIVACY_NOTE = 'Open Food Facts’te Türkçe içerik yoksa yalnızca içindekiler metni makine çevirisi için MyMemory servisine iletilir; barkod ve ürün adı gönderilmez. Çeviriyi ambalajla karşılaştır.';
  const translationMemo = new Map();

  let requestSequence = 0;
  let renderSequence = 0;
  let activeBarcode = '';
  let activeLookup = null;
  let cameraStream = null;
  let scanFrame = 0;
  let currentIngredientEntries = [];
  let currentIngredientLabels = [];
  let currentNutritionItems = [];
  let currentPackageQuantity = '';

  function preloadNutritionTexture(fileName) {
    const image = new Image();
    image.decoding = 'async';
    image.addEventListener('load', () => {
      if (currentNutritionItems.length) {
        renderNutritionPackage(currentNutritionItems, currentPackageQuantity);
      }
      if (currentIngredientEntries.length) {
        renderIngredientPackage(currentIngredientEntries, currentIngredientLabels, currentPackageQuantity);
      }
    });
    image.src = new URL(`./assets/${fileName}`, document.baseURI).href;
    return image;
  }

  const NUTRITION_TEXTURES = {
    crystals: preloadNutritionTexture('nutrition-crystal-texture.jpg'),
    grain: preloadNutritionTexture('nutrition-grain-texture.jpg'),
    liquid: preloadNutritionTexture('nutrition-liquid-texture.jpg'),
    sparkling: preloadNutritionTexture('nutrition-sparkling-texture.jpg'),
    cola: preloadNutritionTexture('nutrition-cola-texture.jpg')
  };

  const resultCards = ['not-found-card', 'unsupported-card', 'manual-entry-card', 'product-card'];

  function show(element, visible) {
    if (!element) return;
    element.classList.toggle('is-hidden', !visible);
  }

  function setStatus(message, kind) {
    const status = $('status-message');
    status.textContent = message || '';
    status.classList.toggle('is-error', kind === 'error');
    show(status, Boolean(message));
  }

  function hideResultCards() {
    resultCards.forEach((id) => show($(id), false));
  }

  function setBusy(isBusy) {
    const button = $('search-button');
    button.disabled = isBusy;
    button.textContent = isBusy ? 'Aranıyor…' : 'Ürünü ara';
  }

  function validBarcode(value) {
    return core.isValidBarcode(value);
  }

  function getManualDatabase() {
    try {
      const stored = localStorage.getItem(MANUAL_STORAGE_KEY);
      const parsed = stored ? JSON.parse(stored) : {};
      return parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : {};
    } catch (_error) {
      return {};
    }
  }

  function getManualProduct(barcode) {
    const product = getManualDatabase()[barcode];
    return core.isValidManualProduct(product, barcode) ? product : null;
  }

  function saveManualProduct(product) {
    const database = getManualDatabase();
    database[product.barcode] = product;
    localStorage.setItem(MANUAL_STORAGE_KEY, JSON.stringify(database));
  }

  function removeManualProduct(barcode) {
    const database = getManualDatabase();
    delete database[barcode];
    localStorage.setItem(MANUAL_STORAGE_KEY, JSON.stringify(database));
  }

  function resetProductVisuals() {
    const image = $('product-image');
    image.onload = null;
    image.onerror = null;
    image.removeAttribute('src');
    image.alt = '';
    image.classList.add('is-loading');
    $('product-image-status').textContent = '';
    show($('product-image-status'), false);
    show($('product-image-panel'), false);
    show($('ingredient-package-component'), false);
    show($('nutrition-package-component'), false);
    show($('product-visuals'), false);
  }

  function updateProductVisualsVisibility() {
    const visuals = $('product-visuals');
    const hasPhoto = !$('product-image-panel').classList.contains('is-hidden');
    const hasIngredientPackage = !$('ingredient-package-component').classList.contains('is-hidden');
    const hasNutritionPackage = !$('nutrition-package-component').classList.contains('is-hidden');
    visuals.classList.toggle('has-photo', hasPhoto);
    visuals.classList.toggle('has-ingredient-package', hasIngredientPackage);
    visuals.classList.toggle('has-nutrition-package', hasNutritionPackage);
    visuals.classList.toggle('has-package', hasIngredientPackage || hasNutritionPackage);
    show(visuals, hasPhoto || hasIngredientPackage || hasNutritionPackage);
  }

  function renderProductPhoto(normalized, generation) {
    const image = $('product-image');
    const urls = normalized.imageUrls || [];
    if (!urls.length) {
      show($('product-image-panel'), false);
      updateProductVisualsVisibility();
      return;
    }

    let imageIndex = 0;
    image.alt = `${String(normalized.name || 'Ürün').trim()} ambalaj fotoğrafı`;
    image.onload = () => {
      if (generation !== renderSequence) return;
      image.classList.remove('is-loading');
      show($('product-image-status'), false);
    };
    image.onerror = () => {
      if (generation !== renderSequence) return;
      imageIndex += 1;
      if (imageIndex < urls.length) {
        image.src = urls[imageIndex];
        return;
      }
      image.classList.add('is-loading');
      $('product-image-status').textContent = 'Ürün fotoğrafı yüklenemedi.';
      show($('product-image-status'), true);
    };
    $('product-image-status').textContent = 'Ürün fotoğrafı yükleniyor…';
    show($('product-image-status'), true);
    show($('product-image-panel'), true);
    updateProductVisualsVisibility();
    image.src = urls[imageIndex];
  }

  function clearProductView() {
    renderSequence += 1;
    currentIngredientEntries = [];
    currentIngredientLabels = [];
    currentNutritionItems = [];
    currentPackageQuantity = '';
    resetProductVisuals();
    hideResultCards();
    $('ingredients-text').textContent = '';
    $('original-ingredients').textContent = '';
    $('ingredient-package-accessible-description').textContent = '';
    $('nutrition-package-accessible-description').textContent = '';
    $('translation-note').textContent = '';
    $('toggle-original-button').textContent = 'Kaynak metni göster';
    $('nutrition-list').replaceChildren();
    $('product-meta').replaceChildren();
    $('ingredient-visual-note').textContent = '';
    $('nutrition-visual-note').textContent = '';
    $('nutrition-package-note').textContent = '';
    $('ingredient-quantity-note').textContent = '';
    $('ingredient-nutrition-note').textContent = '';
    show($('toggle-original-button'), false);
    show($('original-ingredients'), false);
    show($('ingredient-package-component'), false);
    show($('nutrition-package-component'), false);
    show($('nutrition-section'), false);
    show($('allergen-note'), false);
    show($('manual-bottom-note'), false);
    show($('delete-manual-button'), false);
  }

  function setText(id, value) {
    $(id).textContent = value == null ? '' : String(value);
  }

  function showNotFound(barcode) {
    activeLookup = { kind: 'not-found', barcode };
    setText('not-found-title', 'Bu barkod için çevrimiçi eşleşme bulunamadı');
    setText('not-found-copy', `Tam barkod ${barcode} için Open Food Facts’te eşleşme bulunamadı. İstersen ambalajı kontrol ederek ürünü yalnızca bu tarayıcıya ekleyebilirsin.`);
    show($('not-found-card'), true);
    show($('open-manual-button'), !getManualProduct(barcode));
    if (getManualProduct(barcode)) {
      renderProduct(getManualProduct(barcode), {
        manual: true,
        barcode,
        offline: false,
        source: 'Bu barkod için çevrimiçi eşleşme bulunamadı; tam barkodla eşleşen yerel kayıt gösteriliyor.'
      });
    }
  }

  function showLookupFailure(message) {
    activeLookup = { kind: 'error', barcode: activeBarcode };
    setStatus(message, 'error');
    const localProduct = getManualProduct(activeBarcode);
    if (localProduct) {
      renderProduct(localProduct, {
        manual: true,
        barcode: activeBarcode,
        offline: true,
        source: 'Çevrimiçi doğrulama yapılamadı; yalnızca bu cihazda kayıtlı eşleşme gösteriliyor.'
      });
    }
  }

  function classifyOnlineProduct(response, product) {
    const productType = String(product.product_type || response.product_type || '').trim().toLowerCase().replace(/[\s_-]/g, '');
    if (['beauty', 'petfood', 'product', 'nonfood', 'other'].includes(productType)) return 'non-food';
    if (productType === 'food' || productType === 'foodproduct') return 'food';

    const tags = Array.isArray(product.categories_tags) ? product.categories_tags : [];
    const normalizedTags = tags.map((tag) => String(tag).toLowerCase());
    if (normalizedTags.some((tag) => /(?:beauty|cosmetic|skincare|pet-food|petfood|animal-food)/.test(tag))) return 'non-food';
    if (normalizedTags.some((tag) => /(?:^|:)(?:foods?|beverages?|drinks?)(?:$|-)/.test(tag))) return 'food';
    return 'unknown';
  }

  function productTypeDescription(response, product) {
    const type = product.product_type || response.product_type;
    if (type) return `Open Food Facts ürün türü: ${type}.`;
    const categories = product.categories || (Array.isArray(product.categories_tags) ? product.categories_tags.join(', ') : '');
    return categories ? `Kategori kaydı: ${categories}.` : 'Kayıtta ürün türü doğrulanamadı.';
  }

  async function lookupProduct(barcode) {
    requestSequence += 1;
    const thisRequest = requestSequence;
    activeBarcode = barcode;
    activeLookup = { kind: 'loading', barcode };
    setBusy(true);
    let timeout = 0;

    try {
      clearProductView();
      hideResultCards();
      setStatus(`Barkod ${barcode} için tam eşleşme aranıyor…`);

      const url = new URL(`https://world.openfoodfacts.org/api/v3/product/${encodeURIComponent(barcode)}`);
      url.searchParams.set('product_type', 'all');
      url.searchParams.set('fields', API_FIELDS);
      const controller = new AbortController();
      timeout = window.setTimeout(() => controller.abort(), 15000);

      const response = await fetch(url.toString(), {
        method: 'GET',
        headers: { Accept: 'application/json' },
        cache: 'no-store',
        signal: controller.signal
      });
      if (thisRequest !== requestSequence) return;

      if (response.status === 404) {
        setStatus('');
        showNotFound(barcode);
        return;
      }
      if (!response.ok) throw new Error(`Open Food Facts yanıtı: HTTP ${response.status}`);

      const result = await response.json();
      if (thisRequest !== requestSequence) return;
      const product = result && result.product;
      if (!product) {
        const apiStatus = String(result && result.status != null ? result.status : '').toLowerCase();
        if (apiStatus === '0' || apiStatus === 'failure' || apiStatus === 'not-found' || apiStatus === 'not_found') {
          setStatus('');
          showNotFound(barcode);
        } else {
          throw new Error('Kaynak tam barkod için açık bir sonuç döndürmedi.');
        }
        return;
      }

      const returnedCode = String(product.code || (result && result.code) || '').trim();
      if (!returnedCode || returnedCode !== barcode) {
        activeLookup = { kind: 'error', barcode };
        setStatus('Kaynak barkodu tam olarak doğrulamadı. Benzer ürün gösterilmedi; güvenlik için manuel ekleme açılmadı.', 'error');
        return;
      }

      const category = classifyOnlineProduct(result, product);
      if (category !== 'food') {
        activeLookup = { kind: 'unsupported', barcode };
        setText('unsupported-copy', `Barkod ${barcode} ile tam eşleşen bir çevrimiçi kayıt var, ancak gıda olduğu doğrulanmadı. ${productTypeDescription(result, product)} Ürün ayrıntıları gizlendi; bu kayıt manuel ürünle değiştirilemez.`);
        show($('unsupported-card'), true);
        setStatus('');
        return;
      }

      activeLookup = { kind: 'online-food', barcode };
      setStatus('');
      renderProduct(product, { manual: false, barcode, source: 'Open Food Facts · tam barkod eşleşmesi · gıda olarak sınıflandırılmış kayıt.' });
    } catch (error) {
      if (thisRequest !== requestSequence) return;
      const isAbort = error && error.name === 'AbortError';
      showLookupFailure(isAbort
        ? 'Ürün kaynağı zamanında yanıt vermedi. Yeni yerel kayıt eklemek için çevrimiçi eşleşmenin doğrulanması gerekir; bu sorguda manuel ekleme açılmadı.'
        : 'Arama başlatılamadı veya Open Food Facts’e ulaşılamadı. Sayfayı yenileyip yeniden dene; çevrimiçi sonuç doğrulanamadığı için yeni manuel kayıt eklenmedi.');
    } finally {
      if (timeout) window.clearTimeout(timeout);
      if (thisRequest === requestSequence) setBusy(false);
    }
  }

  function normalizeProduct(product, options) {
    const settings = options || {};
    if (settings.manual) {
      return {
        name: product.name,
        brand: product.brand,
        quantity: product.quantity,
        ingredients: product.ingredientsText,
        ingredientsTr: '',
        ingredientEstimates: [],
        allergens: product.allergens,
        nutrition: product.nutrition || {},
        nutritionBasis: product.nutritionBasis || '100g',
        metadata: {},
        imageUrls: [],
        isManual: true
      };
    }
    return {
      name: product.product_name_tr || product.product_name || 'Ürün adı belirtilmemiş',
      brand: product.brands,
      quantity: product.quantity,
      ingredients: product.ingredients_text || product.ingredients_text_with_allergens || '',
      ingredientsTr: product.ingredients_text_tr || '',
      ingredientEstimates: Array.isArray(product.ingredients) ? product.ingredients : [],
      allergens: product.allergens || product.allergens_hierarchy || product.allergens_tags || '',
      nutrition: product.nutriments || {},
      nutritionBasis: product.nutrition_data_per || '',
      metadata: product,
      imageUrls: core.selectProductPhotoUrls(product),
      isManual: false
    };
  }

  function addMetaChip(text) {
    if (!text) return;
    const chip = document.createElement('span');
    chip.className = 'meta-chip';
    chip.textContent = text;
    $('product-meta').append(chip);
  }

  function normalizeNutrientValue(value) {
    if (value == null || value === '') return null;
    const number = typeof value === 'number' ? value : Number(String(value).replace(',', '.'));
    return Number.isFinite(number) && number >= 0 ? number : null;
  }

  function formatNumber(number) {
    return new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 2 }).format(number);
  }

  const NUTRIENT_DEFINITIONS = [
    {
      key: 'energy', label: 'Enerji', unit: 'kcal', reference: 2000, max: 1000,
      candidates: [
        ['energy-kcal_100g', '100g', 1], ['energy-kj_100g', '100g', 1 / 4.184], ['energy_100g', '100g', 1 / 4.184],
        ['energy-kcal_100ml', '100ml', 1], ['energy-kj_100ml', '100ml', 1 / 4.184], ['energy_100ml', '100ml', 1 / 4.184]
      ]
    },
    { key: 'fat', label: 'Yağ', unit: 'g', reference: 70, max: 100, candidates: [['fat_100g', '100g', 1], ['fat_100ml', '100ml', 1]] },
    { key: 'saturatedFat', label: 'Doymuş yağ', unit: 'g', reference: 20, max: 100, candidates: [['saturated-fat_100g', '100g', 1], ['saturated-fat_100ml', '100ml', 1]] },
    { key: 'carbohydrates', label: 'Karbonhidrat', unit: 'g', reference: 260, max: 100, candidates: [['carbohydrates_100g', '100g', 1], ['carbohydrates_100ml', '100ml', 1]] },
    { key: 'sugars', label: 'Şekerler', unit: 'g', reference: 90, max: 100, candidates: [['sugars_100g', '100g', 1], ['sugars_100ml', '100ml', 1]] },
    { key: 'proteins', label: 'Protein', unit: 'g', reference: 50, max: 100, candidates: [['proteins_100g', '100g', 1], ['proteins_100ml', '100ml', 1]] },
    { key: 'salt', label: 'Tuz', unit: 'g', reference: 6, max: 100, candidates: [['salt_100g', '100g', 1], ['salt_100ml', '100ml', 1]] }
  ];

  function findNutrientMeasurement(nutrition, definition, isManual, manualBasis) {
    if (isManual) {
      const value = normalizeNutrientValue(nutrition[definition.key]);
      if (value == null || value > definition.max) return null;
      return { amount: value, basis: manualBasis === '100ml' ? '100ml' : '100g' };
    }
    for (const [key, basis, multiplier] of definition.candidates) {
      const raw = normalizeNutrientValue(nutrition[key]);
      if (raw == null) continue;
      const amount = raw * multiplier;
      if (Number.isFinite(amount) && amount >= 0 && amount <= definition.max) return { amount, basis };
    }
    return null;
  }

  function appendNutritionItem(list, definition, measurement) {
    if (!measurement) return false;
    const item = document.createElement('div');
    item.className = 'nutrition-item';
    const term = document.createElement('dt');
    const amount = document.createElement('dd');
    const amountValue = document.createElement('span');
    const intake = document.createElement('small');
    const percent = Math.round((measurement.amount / definition.reference) * 100);
    term.textContent = definition.label;
    amountValue.textContent = `${formatNumber(measurement.amount)} ${definition.unit} / ${measurement.basis === '100ml' ? '100 ml' : '100 g'}`;
    intake.textContent = `Yetişkin referans alımının yaklaşık %${percent}’i`;
    amount.append(amountValue, intake);
    item.append(term, amount);
    list.append(item);
    return true;
  }

  function renderNutrition(product, normalized) {
    const list = $('nutrition-list');
    list.replaceChildren();
    const nutrition = normalized.nutrition || {};
    const manualBasis = normalized.nutritionBasis || '100g';
    const reported = [];
    NUTRIENT_DEFINITIONS.forEach((definition, order) => {
      const measurement = findNutrientMeasurement(nutrition, definition, normalized.isManual, manualBasis);
      if (!measurement) return;
      appendNutritionItem(list, definition, measurement);
      reported.push({
        id: definition.key,
        label: definition.label,
        amount: measurement.amount,
        unit: definition.unit,
        basis: measurement.basis,
        referencePercent: (measurement.amount / definition.reference) * 100,
        order
      });
    });
    if (reported.length) {
      $('nutrition-section').querySelector('.field-help').textContent = 'Yüzdeler, AB 1169/2011 Ek XIII Bölüm B’deki yetişkin referans alımlarıyla 100 g veya 100 ml için yaklaşık karşılaştırmadır; kişiye özel hedef, üst sınır ya da sağlık önerisi değildir. Eksik değerler bilinmiyor kalır.';
      show($('nutrition-section'), true);
    } else {
      show($('nutrition-section'), false);
    }
    return reported;
  }

  function renderAllergenNote(normalized) {
    const note = $('allergen-note');
    let value = normalized.allergens;
    if (Array.isArray(value)) value = value.map((item) => String(item).replace(/^[a-z]{2}:/i, '').replace(/-/g, ' ')).join(', ');
    value = String(value || '').trim();
    if (value) {
      note.textContent = `Alerjen bilgisi (${normalized.isManual ? 'kullanıcı girişi' : 'kaynak kaydı'}): ${value}. Ambalajı kontrol et.`;
    } else if (normalized.isManual) {
      note.textContent = 'Bu manuel kayıtta alerjen bilgisi girilmemiştir; bu, alerjen olmadığı anlamına gelmez.';
    } else {
      note.textContent = 'Bu kaynak kaydında alerjen bilgisi belirtilmemiş; bu, alerjen olmadığı anlamına gelmez.';
    }
    show(note, true);
  }

  function drawProductMeta(product, options) {
    $('product-meta').replaceChildren();
    addMetaChip(`Barkod ${options.barcode}`);
    if (product.brand) addMetaChip(String(product.brand).trim());
    if (product.quantity) addMetaChip(String(product.quantity).trim());
  }

  function renderProduct(product, options) {
    const settings = options || {};
    const generation = ++renderSequence;
    const normalized = normalizeProduct(product, settings);
    clearProductFieldsOnly();
    $('product-name').textContent = String(normalized.name || 'Ürün adı belirtilmemiş').trim();
    const status = $('product-status');
    status.textContent = normalized.isManual ? 'Kullanıcı girişi · doğrulanmadı' : 'Kaynakta gıda kaydı';
    status.className = `status-pill${normalized.isManual ? ' status-unverified' : ''}`;
    drawProductMeta(normalized, settings);
    const provenance = $('product-provenance');
    provenance.textContent = settings.offline
      ? `${settings.source} İnternet olmadan gösterildi; yeni çevrimiçi eşleşme kontrol edilemedi.`
      : settings.source || (normalized.isManual ? 'Bu kayıt yalnızca bu tarayıcıda saklanır.' : 'Open Food Facts kaynak kaydı.');
    show(provenance, true);
    show($('manual-bottom-note'), normalized.isManual);
    if (normalized.isManual) {
      $('manual-bottom-note').textContent = 'Kullanıcı girişi · doğrulanmadı. Bu kayıt yalnızca bu tarayıcıda tutulur; ortak kataloğa yüklenmez.';
      $('delete-manual-button').dataset.barcode = settings.barcode;
      $('delete-manual-button').dataset.offline = settings.offline ? 'true' : 'false';
      show($('delete-manual-button'), true);
    }
    const nutritionItems = renderNutrition(product, normalized);
    renderAllergenNote(normalized);

    const sourceText = String(normalized.ingredients || normalized.ingredientsTr || '').trim();
    const turkishText = String(normalized.ingredientsTr || '').trim();
    const sourceEntries = core.attachOpenFoodFactsEstimates(
      core.parseIngredients(sourceText),
      normalized.ingredientEstimates
    );
    currentIngredientEntries = sourceEntries;
    currentIngredientLabels = sourceEntries.map((entry) => entry.name);
    $('ingredients-text').textContent = sourceText ? core.stripIngredientPrefix(sourceText) : 'Bu kayıtta içindekiler listesi belirtilmemiş.';
    $('translation-note').textContent = sourceText
      ? 'İçindekiler metni hazırlanıyor…'
      : 'İçindekiler bilgisi kaynağa eklenmemiş; eksik bilgi tahmin edilmez.';
    show($('product-card'), true);
    currentNutritionItems = nutritionItems.slice();
    currentPackageQuantity = normalized.quantity || '';
    if (nutritionItems.length > 0) {
      renderNutritionPackage(nutritionItems, currentPackageQuantity);
    } else {
      show($('nutrition-package-component'), false);
    }
    if (sourceEntries.length > 0) {
      renderIngredientPackage(sourceEntries, currentIngredientLabels, currentPackageQuantity);
    } else {
      show($('ingredient-package-component'), false);
    }
    renderProductPhoto(normalized, generation);

    if (!sourceText) {
      show($('toggle-original-button'), false);
      return;
    }

    const language = core.detectSourceLanguage(sourceText, normalized.metadata);
    if (turkishText) {
      const translatedEntries = core.parseIngredients(turkishText);
      if (sourceEntries.length && translatedEntries.length) {
        const names = sourceEntries.map((entry, index) => translatedEntries[index] ? translatedEntries[index].name : entry.name);
        const displayText = core.formatTranslatedIngredients(sourceEntries, names);
        finishIngredientDisplay(generation, sourceText, displayText, names,
          'Open Food Facts’in Türkçe içindekiler alanı kullanıldı. Yüzde bilgileri kaynak metinden korunmuştur.');
      } else {
        finishIngredientDisplay(generation, sourceText, turkishText, sourceEntries.map((entry) => entry.name),
          'Open Food Facts’in Türkçe içindekiler alanı kullanıldı.');
      }
      return;
    }

    if (language === 'tr') {
      finishIngredientDisplay(generation, sourceText, core.stripIngredientPrefix(sourceText), sourceEntries.map((entry) => entry.name),
        'Kaynak içindekiler metni Türkçe; çeviri gerekmedi.');
      return;
    }

    if (!sourceEntries.length) {
      translateWholeText(sourceText, language).then((result) => {
        if (generation !== renderSequence) return;
        const note = result.translated
          ? `Makine çevirisi (${language} → Türkçe). ${TRANSLATION_PRIVACY_NOTE}`
          : `Otomatik çeviri tamamlanamadı; kaynak metin gösteriliyor. ${TRANSLATION_PRIVACY_NOTE}`;
        finishIngredientDisplay(generation, sourceText, result.text, [], note);
      });
      return;
    }

    $('translation-note').textContent = `İçindekiler Türkçeye çevriliyor (${language} → Türkçe). ${TRANSLATION_PRIVACY_NOTE}`;
    translateIngredientEntries(sourceEntries, language).then((result) => {
      if (generation !== renderSequence) return;
      const displayText = core.formatTranslatedIngredients(sourceEntries, result.names);
      const note = result.complete
        ? `Makine çevirisi (${language} → Türkçe); ambalaj metninin yerine geçmez. ${TRANSLATION_PRIVACY_NOTE}`
        : `Bazı terimler çevrilemedi; çevrimdışı sözlükte bulunanlar çevrildi. Orijinal kaynak metni açıp ambalajla karşılaştır. ${TRANSLATION_PRIVACY_NOTE}`;
      finishIngredientDisplay(generation, sourceText, displayText, result.names, note);
    });
  }

  function clearProductFieldsOnly() {
    hideResultCards();
    currentIngredientEntries = [];
    currentIngredientLabels = [];
    currentNutritionItems = [];
    currentPackageQuantity = '';
    resetProductVisuals();
    $('toggle-original-button').textContent = 'Kaynak metni göster';
    $('product-meta').replaceChildren();
    $('nutrition-list').replaceChildren();
    show($('nutrition-section'), false);
    show($('allergen-note'), false);
    show($('manual-bottom-note'), false);
    show($('delete-manual-button'), false);
    show($('original-ingredients'), false);
    show($('toggle-original-button'), false);
  }

  function finishIngredientDisplay(generation, sourceText, displayText, names, note) {
    if (generation !== renderSequence) return;
    $('ingredients-text').textContent = displayText || core.stripIngredientPrefix(sourceText);
    $('translation-note').textContent = note;
    $('original-ingredients').textContent = core.stripIngredientPrefix(sourceText);
    const hasDifferentSource = core.normalizeText(displayText) !== core.normalizeText(core.stripIngredientPrefix(sourceText));
    show($('toggle-original-button'), hasDifferentSource);
    show($('original-ingredients'), false);
    currentIngredientLabels = names.length ? names : currentIngredientEntries.map((entry) => entry.name);
    if (currentIngredientEntries.length) renderIngredientPackage(currentIngredientEntries, currentIngredientLabels, currentPackageQuantity);
  }

  function splitLongText(text, maxLength) {
    const words = String(text).split(/\s+/);
    const chunks = [];
    let current = '';
    words.forEach((word) => {
      if (!word) return;
      if (current && current.length + word.length + 1 > maxLength) {
        chunks.push(current);
        current = word;
      } else {
        current += (current ? ' ' : '') + word;
      }
    });
    if (current) chunks.push(current);
    return chunks;
  }

  async function requestMyMemory(text, sourceLanguage) {
    const value = String(text || '').trim();
    if (!value) return '';
    const memoKey = `${sourceLanguage}|${value}`;
    if (translationMemo.has(memoKey)) return translationMemo.get(memoKey);

    const chunks = splitLongText(value, 430);
    const translatedChunks = [];
    for (const chunk of chunks) {
      const endpoint = new URL('https://api.mymemory.translated.net/get');
      endpoint.searchParams.set('q', chunk);
      endpoint.searchParams.set('langpair', `${sourceLanguage}|tr`);
      const controller = new AbortController();
      const timeout = window.setTimeout(() => controller.abort(), 12000);
      let payload;
      try {
        const response = await fetch(endpoint.toString(), {
          headers: { Accept: 'application/json' },
          cache: 'no-store',
          signal: controller.signal
        });
        if (!response.ok) throw new Error(`Çeviri servisi HTTP ${response.status}`);
        payload = await response.json();
      } finally {
        window.clearTimeout(timeout);
      }
      const translated = payload && payload.responseData && payload.responseData.translatedText;
      const status = Number(payload && payload.responseStatus);
      if (!translated || (Number.isFinite(status) && status !== 200)) throw new Error('Çeviri servisi metin döndürmedi.');
      translatedChunks.push(String(translated));
    }
    const result = translatedChunks.join(' ');
    translationMemo.set(memoKey, result);
    return result;
  }

  async function translateWholeText(text, sourceLanguage) {
    try {
      const translated = await requestMyMemory(text, sourceLanguage);
      return { text: translated || text, translated: Boolean(translated) };
    } catch (_error) {
      const fallback = core.translateWithDictionary(text);
      return { text: fallback.replacements ? fallback.text : text, translated: fallback.replacements > 0 };
    }
  }

  async function translateIngredientEntries(entries, sourceLanguage) {
    const names = new Array(entries.length);
    const failures = new Array(entries.length).fill(false);
    let cursor = 0;
    async function worker() {
      while (cursor < entries.length) {
        const index = cursor;
        cursor += 1;
        const name = entries[index].name;
        try {
          names[index] = await requestMyMemory(name, sourceLanguage);
          if (!names[index]) throw new Error('Boş çeviri.');
        } catch (_error) {
          const fallback = core.translateWithDictionary(name);
          names[index] = fallback.replacements ? fallback.text : name;
          failures[index] = true;
        }
      }
    }
    await Promise.all(Array.from({ length: Math.min(3, entries.length) }, () => worker()));
    return { names, complete: failures.every((failed) => !failed) };
  }

  const MATERIAL_STYLES = {
    sugar: { colors: ['#f1d9a6', '#d5af6c', '#fff0cb'], kind: 'granule' },
    oil: { colors: ['#e7bd35', '#c88d1b', '#f7d968'], kind: 'liquid' },
    salt: { colors: ['#fbfbf8', '#e1e4df', '#ffffff'], kind: 'crystal' },
    yeast: { colors: ['#ead8b3', '#c5a36c', '#f7edd5'], kind: 'granule' },
    flour: { colors: ['#f0e5cf', '#cfb995', '#fff8ea'], kind: 'powder' },
    grain: { colors: ['#c99a54', '#966a35', '#e4c17f'], kind: 'grain' },
    cocoa: { colors: ['#76503c', '#43291f', '#a77956'], kind: 'grain' },
    dairy: { colors: ['#f4eddb', '#d2c5a8', '#fffaf0'], kind: 'powder' },
    water: { colors: ['#e5f3f7', '#b9dce7', '#f8fdff'], kind: 'liquid' },
    honey: { colors: ['#c98320', '#9b5217', '#f2b747'], kind: 'liquid' },
    herb: { colors: ['#668550', '#385639', '#9ab46b'], kind: 'herb' },
    generic: { colors: ['#cba875', '#9b7950', '#e6c99a'], kind: 'grain' }
  };
  const NUTRITION_LAYER_MATERIALS = {
    energy: 'water',
    fat: 'oil',
    saturatedFat: 'cocoa',
    carbohydrates: 'cocoa',
    sugars: 'sugar',
    proteins: 'dairy',
    salt: 'salt'
  };
  const NUTRITION_LAYER_TEXTURES = {
    energy: 'sparkling',
    fat: 'liquid',
    saturatedFat: 'cola',
    carbohydrates: 'cola',
    sugars: 'crystals',
    proteins: 'grain',
    salt: 'crystals'
  };
  const NUTRITION_LAYER_TINTS = {
    energy: '#b8d7e5',
    fat: '#e7bd35',
    saturatedFat: '#71351f',
    carbohydrates: '#71351f',
    sugars: '#f2eadb',
    proteins: '#ded2bb',
    salt: '#f4f5f0'
  };

  function materialStyle(material, ingredientName) {
    const name = core.normalizeText(ingredientName);
    if (material === 'flour' && /(?:whole ?grain|wholemeal|tam tahilli|tam bugday|kepekli)/.test(name)) {
      return { colors: ['#d8c197', '#9c754b', '#f0dfbf'], kind: 'bran' };
    }
    if (material === 'flour' && /(?:rye|cavdar)/.test(name)) {
      return { colors: ['#e5d2af', '#b18e61', '#f6ead5'], kind: 'powder' };
    }
    return MATERIAL_STYLES[material] || MATERIAL_STYLES.generic;
  }

  const GLASS_VESSEL_LOGICAL_WIDTH = 346;
  const GLASS_VESSEL_LOGICAL_HEIGHT = 517;
  const GLASS_VESSEL_CONTENT_LEFT = 64;
  const GLASS_VESSEL_CONTENT_RIGHT = 282;
  const GLASS_VESSEL_CONTENT_TOP = 104;
  const GLASS_VESSEL_CONTENT_BOTTOM = 454;
  const GLASS_VESSEL_CONTENT_WIDTH = GLASS_VESSEL_CONTENT_RIGHT - GLASS_VESSEL_CONTENT_LEFT;
  const GLASS_VESSEL_CONTENT_CENTER_X = GLASS_VESSEL_LOGICAL_WIDTH / 2;

  function glassVesselInteriorPath(context) {
    context.beginPath();
    context.moveTo(68, 104);
    context.lineTo(278, 104);
    context.quadraticCurveTo(282, 104, 282, 110);
    context.lineTo(282, 444);
    context.quadraticCurveTo(282, 454, 272, 454);
    context.lineTo(74, 454);
    context.quadraticCurveTo(64, 454, 64, 444);
    context.lineTo(64, 110);
    context.quadraticCurveTo(64, 104, 68, 104);
    context.closePath();
  }

  function glassVesselOuterPath(context) {
    context.beginPath();
    context.moveTo(61, 92);
    context.lineTo(285, 92);
    context.quadraticCurveTo(299, 92, 299, 107);
    context.lineTo(299, 450);
    context.quadraticCurveTo(299, 474, 275, 474);
    context.lineTo(71, 474);
    context.quadraticCurveTo(47, 474, 47, 450);
    context.lineTo(47, 107);
    context.quadraticCurveTo(47, 92, 61, 92);
    context.closePath();
  }

  function drawGlassVesselBase(context) {
    const glass = context.createLinearGradient(47, 0, 299, 0);
    glass.addColorStop(0, 'rgba(166, 189, 191, 0.34)');
    glass.addColorStop(0.08, 'rgba(245, 250, 250, 0.2)');
    glass.addColorStop(0.5, 'rgba(255, 255, 255, 0.06)');
    glass.addColorStop(0.92, 'rgba(242, 249, 249, 0.18)');
    glass.addColorStop(1, 'rgba(153, 178, 180, 0.32)');
    glassVesselOuterPath(context);
    context.fillStyle = glass;
    context.fill();

    glassVesselInteriorPath(context);
    context.fillStyle = 'rgba(255, 255, 255, 0.045)';
    context.fill();
  }

  function drawGlassVesselFinish(context) {
    context.save();

    glassVesselOuterPath(context);
    context.strokeStyle = 'rgba(104, 126, 128, 0.7)';
    context.lineWidth = 1.65;
    context.stroke();

    context.beginPath();
    context.moveTo(54, 110);
    context.lineTo(54, 445);
    context.moveTo(64, 116);
    context.lineTo(64, 437);
    context.moveTo(292, 110);
    context.lineTo(292, 445);
    context.moveTo(281, 116);
    context.lineTo(281, 437);
    context.strokeStyle = 'rgba(255, 255, 255, 0.78)';
    context.lineWidth = 2.1;
    context.stroke();

    context.beginPath();
    context.moveTo(50, 449);
    context.quadraticCurveTo(173, 467, 296, 449);
    context.strokeStyle = 'rgba(104, 126, 128, 0.52)';
    context.lineWidth = 1.2;
    context.stroke();
    context.beginPath();
    context.moveTo(64, 452);
    context.quadraticCurveTo(173, 461, 282, 452);
    context.strokeStyle = 'rgba(255, 255, 255, 0.84)';
    context.lineWidth = 0.8;
    context.stroke();

    const rim = context.createLinearGradient(0, 77, 0, 112);
    rim.addColorStop(0, 'rgba(248, 252, 251, 0.86)');
    rim.addColorStop(0.52, 'rgba(207, 222, 222, 0.75)');
    rim.addColorStop(1, 'rgba(250, 253, 253, 0.9)');
    context.beginPath();
    context.ellipse(173, 94.5, 130, 17.5, 0, 0, Math.PI * 2);
    context.fillStyle = rim;
    context.fill();
    context.strokeStyle = 'rgba(104, 126, 128, 0.66)';
    context.lineWidth = 1.35;
    context.stroke();

    context.beginPath();
    context.ellipse(173, 95, 118, 10, 0, 0, Math.PI * 2);
    context.strokeStyle = 'rgba(255, 255, 255, 0.94)';
    context.lineWidth = 0.9;
    context.stroke();
    context.restore();
  }

  function seededRandom(seed) {
    let value = seed >>> 0;
    return () => {
      value = (value * 1664525 + 1013904223) >>> 0;
      return value / 4294967296;
    };
  }

  function drawMaterialTexture(context, yTop, yBottom, textureKind, tint) {
    const image = NUTRITION_TEXTURES[textureKind];
    if (!image || !image.complete || !image.naturalWidth) return false;
    const pattern = context.createPattern(image, 'repeat');
    if (!pattern) return false;

    const height = Math.max(0.1, yBottom - yTop);
    context.save();
    context.globalCompositeOperation = 'multiply';
    context.globalAlpha = textureKind === 'liquid' ? 0.76 : 0.84;
    context.fillStyle = pattern;
    context.fillRect(GLASS_VESSEL_CONTENT_LEFT, yTop, GLASS_VESSEL_CONTENT_WIDTH, height);
    context.globalCompositeOperation = 'source-atop';
    context.globalAlpha = 0.16;
    context.fillStyle = tint;
    context.fillRect(GLASS_VESSEL_CONTENT_LEFT, yTop, GLASS_VESSEL_CONTENT_WIDTH, height);
    context.restore();
    return true;
  }

  function drawIngredientLayer(context, yTop, yBottom, material, seed, ingredientName, textureOverride, textureTint) {
    const style = materialStyle(material, ingredientName);
    const height = Math.max(0, yBottom - yTop);
    if (height <= 0.1) return;
    const gradient = context.createLinearGradient(GLASS_VESSEL_CONTENT_LEFT, yTop, GLASS_VESSEL_CONTENT_RIGHT, yTop);
    gradient.addColorStop(0, style.colors[1]);
    gradient.addColorStop(0.12, style.colors[0]);
    gradient.addColorStop(0.78, style.colors[2]);
    gradient.addColorStop(1, style.colors[1]);
    context.fillStyle = gradient;
    context.fillRect(GLASS_VESSEL_CONTENT_LEFT, yTop, GLASS_VESSEL_CONTENT_WIDTH, height + 0.5);
    const textureKind = textureOverride || (
      material === 'water' ? 'sparkling'
        : material === 'cocoa' ? 'cola'
          : style.kind === 'liquid' ? 'liquid'
            : ['crystal', 'granule'].includes(style.kind) ? 'crystals' : 'grain'
    );
    const hasTexture = drawMaterialTexture(
      context,
      yTop,
      yBottom,
      textureKind,
      textureTint || style.colors[0]
    );
    const liquidAppearance = style.kind === 'liquid' || textureKind === 'sparkling' || textureKind === 'cola';

    if (liquidAppearance) {
      context.fillStyle = `${style.colors[0]}55`;
      context.fillRect(GLASS_VESSEL_CONTENT_LEFT + 4, yTop, GLASS_VESSEL_CONTENT_WIDTH - 8, Math.max(1.5, height * 0.36));
      context.beginPath();
      context.moveTo(GLASS_VESSEL_CONTENT_LEFT + 2, yTop + Math.min(3, height / 3));
      for (let x = GLASS_VESSEL_CONTENT_LEFT + 2; x <= GLASS_VESSEL_CONTENT_RIGHT - 2; x += 14) {
        context.quadraticCurveTo(x + 5, yTop - Math.min(3, height / 5), x + 12, yTop + Math.min(2, height / 5));
      }
      context.strokeStyle = `${style.colors[2]}aa`;
      context.lineWidth = 1.2;
      context.stroke();
    } else if (!hasTexture) {
      const random = seededRandom(seed * 997 + Math.round(yTop * 10));
      const availableArea = GLASS_VESSEL_CONTENT_WIDTH * height;
      const divisor = style.kind === 'powder' ? 54 : style.kind === 'bran' ? 48 : style.kind === 'crystal' ? 48 : 105;
      const count = Math.min(650, Math.floor(availableArea / divisor));
      for (let index = 0; index < count; index += 1) {
        const x = GLASS_VESSEL_CONTENT_LEFT + 4 + random() * (GLASS_VESSEL_CONTENT_WIDTH - 8);
        const y = yTop + random() * height;
        const radius = style.kind === 'powder'
          ? 0.45 + random() * 1.1
          : style.kind === 'crystal'
            ? 0.9 + random() * 1.4
            : style.kind === 'bran'
              ? 0.8 + random() * 1.7
              : 0.75 + random() * 1.55;
        context.globalAlpha = style.kind === 'crystal'
          ? 0.62 + random() * 0.3
          : style.kind === 'bran' && random() > 0.38
            ? 0.54
            : 0.18 + random() * 0.3;
        context.fillStyle = style.kind === 'bran' && random() > 0.42
          ? '#8e7049'
          : (random() > 0.5 ? style.colors[1] : style.colors[2]);
        context.beginPath();
        if (style.kind === 'crystal') {
          const angle = random() * Math.PI / 4;
          context.save();
          context.translate(x, y);
          context.rotate(angle);
          context.moveTo(0, -radius);
          context.lineTo(radius * 0.75, 0);
          context.lineTo(0, radius);
          context.lineTo(-radius * 0.75, 0);
          context.closePath();
          context.fill();
          context.restore();
        } else if (['grain', 'granule', 'bran'].includes(style.kind)) {
          context.ellipse(x, y, radius * (style.kind === 'bran' ? 1.8 : 1.5), Math.max(0.45, radius * 0.65), random() * Math.PI, 0, Math.PI * 2);
          context.fill();
        } else {
          context.arc(x, y, radius, 0, Math.PI * 2);
          context.fill();
        }
      }
      context.globalAlpha = 1;
      if (style.kind === 'herb' && height > 7) {
        context.strokeStyle = '#29462d88';
        context.lineWidth = 1;
        for (let index = 0; index < Math.min(26, Math.floor(height)); index += 1) {
          const x = GLASS_VESSEL_CONTENT_LEFT + 8 + random() * (GLASS_VESSEL_CONTENT_WIDTH - 16);
          const y = yTop + random() * height;
          context.beginPath();
          context.moveTo(x, y);
          context.lineTo(x + (random() - 0.5) * 8, y - 2 - random() * 4);
          context.stroke();
        }
      }
    }
    if (!liquidAppearance) {
      context.beginPath();
      context.moveTo(GLASS_VESSEL_CONTENT_LEFT + 2, yTop + 0.5);
      context.lineTo(GLASS_VESSEL_CONTENT_RIGHT - 2, yTop + 0.5);
      context.strokeStyle = 'rgba(79, 65, 43, 0.2)';
      context.lineWidth = 1;
      context.stroke();
    }
  }

  function fitCanvasText(context, text, maxWidth) {
    let fitted = String(text || '').trim();
    while (fitted.length > 1 && context.measureText(`${fitted}…`).width > maxWidth) {
      fitted = fitted.slice(0, -1).trimEnd();
    }
    return fitted.length < String(text || '').trim().length ? `${fitted}…` : fitted;
  }

  function wrapCanvasText(context, text, maxWidth, maxLines) {
    const words = String(text || '').split(/\s+/).filter(Boolean);
    const lines = [];
    let line = '';
    for (let index = 0; index < words.length; index += 1) {
      const candidate = line ? `${line} ${words[index]}` : words[index];
      if (context.measureText(candidate).width <= maxWidth) {
        line = candidate;
        continue;
      }
      if (line) lines.push(line);
      line = context.measureText(words[index]).width > maxWidth
        ? fitCanvasText(context, words[index], maxWidth)
        : words[index];
      if (lines.length >= maxLines - 1 && index < words.length - 1) {
        lines.push(fitCanvasText(context, [line, ...words.slice(index + 1)].join(' '), maxWidth));
        return lines.slice(0, maxLines);
      }
    }
    if (line) lines.push(line);
    if (lines.length > maxLines) {
      const kept = lines.slice(0, maxLines);
      kept[maxLines - 1] = fitCanvasText(context, `${kept[maxLines - 1]} ${lines.slice(maxLines).join(' ')}`, maxWidth);
      return kept;
    }
    return lines;
  }

  function drawRoundedLabel(context, x, y, width, height, radius) {
    context.beginPath();
    context.moveTo(x + radius, y);
    context.lineTo(x + width - radius, y);
    context.quadraticCurveTo(x + width, y, x + width, y + radius);
    context.lineTo(x + width, y + height - radius);
    context.quadraticCurveTo(x + width, y + height, x + width - radius, y + height);
    context.lineTo(x + radius, y + height);
    context.quadraticCurveTo(x, y + height, x, y + height - radius);
    context.lineTo(x, y + radius);
    context.quadraticCurveTo(x, y, x + radius, y);
    context.closePath();
  }

  function drawIngredientLabel(context, label, detail, centerY, layerHeight) {
    const compact = layerHeight < 30;
    const fontSize = Math.min(13, Math.max(compact ? 6 : 8.5, layerHeight * (compact ? 0.34 : 0.24)));
    const lineHeight = fontSize * 1.15;
    const maxTextWidth = GLASS_VESSEL_CONTENT_WIDTH - 24;
    const displayName = core.formatLayerLabel(label);
    const inlineDetail = compact && detail ? ` · ${detail}` : '';
    const separateDetail = Boolean(detail) && !compact;
    const verticalPadding = compact ? Math.max(1, Math.min(2, layerHeight * 0.08)) : 4;
    context.save();
    context.textAlign = 'center';
    context.textBaseline = 'middle';
    context.font = `700 ${fontSize}px system-ui, sans-serif`;
    const nameLines = wrapCanvasText(
      context,
      `${displayName}${inlineDetail}`,
      maxTextWidth - 16,
      !compact && layerHeight > 50 ? 2 : 1
    );
    const nameWidth = Math.max(...nameLines.map((line) => context.measureText(line).width), 0);
    let detailSize = 0;
    let detailWidth = 0;
    if (separateDetail) {
      detailSize = Math.max(7.5, fontSize * 0.77);
      context.font = `600 ${detailSize}px system-ui, sans-serif`;
      detailWidth = context.measureText(detail).width;
    }
    const contentWidth = Math.max(nameWidth, detailWidth);
    const badgeWidth = Math.min(maxTextWidth, Math.max(62, contentWidth + 16));
    const contentHeight = nameLines.length * lineHeight + (separateDetail ? detailSize * 1.25 + 2 : 0);
    const badgeHeight = contentHeight + verticalPadding * 2;
    const x = GLASS_VESSEL_CONTENT_CENTER_X - badgeWidth / 2;
    const y = centerY - badgeHeight / 2;

    drawRoundedLabel(context, x, y, badgeWidth, badgeHeight, 7);
    context.fillStyle = 'rgba(250, 252, 247, 0.88)';
    context.fill();
    context.strokeStyle = 'rgba(35, 76, 48, 0.34)';
    context.lineWidth = 0.8;
    context.stroke();

    context.fillStyle = '#26372c';
    context.font = `700 ${fontSize}px system-ui, sans-serif`;
    const firstBaseline = y + verticalPadding + lineHeight / 2;
    nameLines.forEach((line, index) => context.fillText(line, GLASS_VESSEL_CONTENT_CENTER_X, firstBaseline + index * lineHeight, badgeWidth - 12));
    if (separateDetail) {
      context.fillStyle = '#48674f';
      context.font = `600 ${detailSize}px system-ui, sans-serif`;
      context.fillText(detail, GLASS_VESSEL_CONTENT_CENTER_X, y + badgeHeight - detailSize * 0.72 - verticalPadding * 0.65, badgeWidth - 12);
    }
    context.restore();
  }

  function percentLabel(value) {
    return `${formatNumber(value)}%`;
  }

  function renderIngredientPackage(entries, labels, packageQuantity) {
    $('ingredient-package-title').textContent = 'İçerik dağılımı';
    const hasOpenFoodFactsEstimates = entries.some((entry) => entry.declaredPercent == null
      && core.ingredientPercent(entry)?.source === 'openfoodfacts-estimate');
    $('ingredient-package-subtitle').textContent = hasOpenFoodFactsEstimates
      ? 'Ambalaj beyanları ve Open Food Facts tahminleri · dikey şeffaf cam kap şeması'
      : 'Ambalajda beyan edilen yüzdeler ve kalan pay · dikey şeffaf cam kap şeması';
    const canvas = $('ingredient-package-canvas');
    const context = canvas.getContext('2d');
    const component = $('ingredient-package-component');
    if (!context || !entries.length) {
      show(component, false);
      updateProductVisualsVisibility();
      return;
    }
    const logicalWidth = GLASS_VESSEL_LOGICAL_WIDTH;
    const logicalHeight = GLASS_VESSEL_LOGICAL_HEIGHT;
    const pixelRatio = Math.min(window.devicePixelRatio || 1, 2);
    if (canvas.width !== Math.round(logicalWidth * pixelRatio) || canvas.height !== Math.round(logicalHeight * pixelRatio)) {
      canvas.width = Math.round(logicalWidth * pixelRatio);
      canvas.height = Math.round(logicalHeight * pixelRatio);
    }
    context.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0);
    context.clearRect(0, 0, logicalWidth, logicalHeight);
    drawGlassVesselBase(context);

    const layers = core.buildIngredientCompositionLayers(entries);
    const fractions = core.ingredientCompositionHeightFractions(layers);
    const topLimit = GLASS_VESSEL_CONTENT_TOP;
    const bottomLimit = GLASS_VESSEL_CONTENT_BOTTOM;
    const totalHeight = bottomLimit - topLimit;
    const accessibleLayers = [];
    const layerPositions = [];
    glassVesselInteriorPath(context);
    context.save();
    context.clip();
    let bottom = bottomLimit;
    layers.forEach((layer, index) => {
      const height = totalHeight * fractions[index];
      const top = bottom - height;
      drawIngredientLayer(context, top, bottom, layer.material, index + 1, layer.ingredient.name);
      layerPositions.push({ layer, index, top, height });
      bottom = top;
    });
    context.restore();

    glassVesselInteriorPath(context);
    context.save();
    context.clip();
    layerPositions.forEach(({ layer, top, height }) => {
      const originalIndex = entries.indexOf(layer.ingredient);
      const label = core.formatLayerLabel(
        labels[originalIndex] || layer.ingredient.name
      );
      const percent = layer.isRemainder
        ? `Kalan ≈ ${percentLabel(layer.sharePercent)}`
        : layer.hasDeclaredPercent
          ? percentLabel(layer.ingredient.declaredPercent)
          : layer.hasEstimatedPercent
            ? `≈ ${percentLabel(layer.ingredient.openFoodFactsPercentEstimate)}`
            : '';
      drawIngredientLabel(context, label, percent, top + height / 2, height);
      if (layer.isRemainder) {
        const groupedNames = layer.groupedIngredientNames.map((name) => {
          const index = entries.findIndex((entry) => entry.name === name);
          return labels[index] || name;
        });
        const groupText = groupedNames.length ? ` (${groupedNames.join(', ')})` : '';
        const remainderLabel = core.formatLayerLabel(layer.ingredient.name);
        accessibleLayers.push(`${remainderLabel}${groupText}, kalan pay yaklaşık ${percentLabel(layer.sharePercent)}; katkı maddesi olduğu varsayılmaz`);
      } else if (layer.hasDeclaredPercent) {
        accessibleLayers.push(`${label}, ambalaj/kaynak metninde beyan edilen ${percentLabel(layer.ingredient.declaredPercent)}`);
      } else if (layer.hasEstimatedPercent) {
        accessibleLayers.push(`${label}, Open Food Facts tahmini yaklaşık ${percentLabel(layer.ingredient.openFoodFactsPercentEstimate)}; üretici reçetesi değildir`);
      } else {
        accessibleLayers.push(`${label}, yüzdesi bilinmiyor${layer.isIllustrative ? ', görsel yüksekliği temsili' : ''}`);
      }
    });
    context.restore();
    drawGlassVesselFinish(context);
    $('ingredient-package-accessible-description').textContent = `Dikey şeffaf cam kaptaki içerik katmanları alttan üste: ${accessibleLayers.join('; ')}.`;

    const declaredEntries = entries.filter((entry) => entry.declaredPercent != null);
    const estimatedEntries = entries.filter((entry) => entry.declaredPercent == null
      && core.ingredientPercent(entry)?.source === 'openfoodfacts-estimate');
    const unmeasuredEntries = entries.filter((entry) => !core.ingredientPercent(entry));
    const quantifiedTotal = entries.reduce((sum, entry) => sum + (core.ingredientPercent(entry)?.value || 0), 0);
    const declaredTotal = declaredEntries.reduce((sum, entry) => sum + entry.declaredPercent, 0);
    const inconsistent = layers.some((layer) => layer.normalizedForDisplay);
    const silhouetteCaveat = 'Dikey düz şeffaf cam kap görseli şematiktir; katman yükseklikleri gerçek miktarı, malzeme yoğunluğunu veya fiziksel dağılımı göstermez.';
    let note = '';
    if (!declaredEntries.length && !estimatedEntries.length) {
      note = `Bu kayıtta açık etiket yüzdesi veya Open Food Facts tahmini yok. Katmanlar eşit ve temsili gösterilir; gerçek oranı göstermez. ${silhouetteCaveat}`;
    } else if (inconsistent) {
      const sourceDescription = estimatedEntries.length
        ? 'Etiket beyanları ve Open Food Facts tahminleri'
        : 'Ambalajda beyan edilen yüzdeler';
      const estimateCaveat = estimatedEntries.length
        ? ' Tahminler üretici reçetesi değildir; GıdAnaliz besin tablosundan tekil içerik miktarı çıkarmaz.'
        : '';
      note = `${sourceDescription} toplamı %${formatNumber(quantifiedTotal)} ile tutarlı değil. Katman yükseklikleri yalnızca görsel için normalize edildi; etiket yüzdeleri korunur.${estimateCaveat} ${silhouetteCaveat}`;
    } else if (estimatedEntries.length) {
      const estimateDisclaimer = `Open Food Facts yüzdeleri tahmindir; üretici tarafından doğrulanmış reçete miktarı değildir. Ambalajda açıkça belirtilen yüzdeler önceliklidir; GıdAnaliz besin tablosundan tekil içerik miktarı çıkarmaz. ${silhouetteCaveat}`;
      if (unmeasuredEntries.length) {
        const groupNames = unmeasuredEntries.map((entry) => {
          const index = entries.indexOf(entry);
          return labels[index] || entry.name;
        });
        note = `${estimateDisclaimer} Tahmini veya beyan edilmiş yüzdesi olmayan içerikler (${groupNames.join(', ')}) kalan yaklaşık %${formatNumber(Math.max(0, 100 - quantifiedTotal))} payda birlikte gösterilir; bu pay katkı maddesi anlamına gelmez.`;
      } else if (quantifiedTotal < 100) {
        note = `${estimateDisclaimer} Açıklanan ve tahmin edilen yüzdeler toplamı yaklaşık %${formatNumber(quantifiedTotal)}; kalan pay Open Food Facts verisinde ölçülmemiştir.`;
      } else {
        note = `${estimateDisclaimer} Katmanlar mevcut tahminleri karşılaştırır; gerçek üretim reçetesini göstermez.`;
      }
    } else if (unmeasuredEntries.length) {
      const groupNames = unmeasuredEntries.map((entry) => {
        const index = entries.indexOf(entry);
        return labels[index] || entry.name;
      });
      note = `Ambalajda açıkça bildirilen yüzdeler korunur. Yüzdesi belirtilmeyen içerikler (${groupNames.join(', ')}) kalan payda birlikte gösterilir; bu pay katkı maddesi anlamına gelmez. ${silhouetteCaveat}`;
    } else if (declaredTotal < 100) {
      note = `Ambalajda açıkça verilen yüzdeler toplamı %${formatNumber(declaredTotal)}. Kalan yaklaşık %${formatNumber(100 - declaredTotal)} “bildirilmeyen kısım”dır; ana içerik veya katkı maddesi olduğu varsayılmaz. ${silhouetteCaveat}`;
    } else {
      note = `Ambalajda açıkça beyan edilen içerik yüzdeleri gösterilir; belirtilmeyen miktarlar uydurulmaz. ${silhouetteCaveat}`;
    }
    $('ingredient-visual-note').textContent = note;
    renderIngredientPackageNote(entries, packageQuantity, layers, labels);
    renderIngredientNutritionNote(currentNutritionItems, packageQuantity);
    show(component, true);
    updateProductVisualsVisibility();
  }

  function renderIngredientPackageNote(entries, packageQuantity, layers, labels) {
    const note = $('ingredient-quantity-note');
    const measured = entries.filter((entry) => entry.declaredPercent != null);
    if (!measured.length) {
      note.textContent = '';
      show(note, false);
      return;
    }
    const quantity = core.parsePackageQuantity(packageQuantity);
    const declaredTotal = measured.reduce((sum, entry) => sum + entry.declaredPercent, 0);
    if (!quantity) {
      note.textContent = 'İçerik yüzdeleri tam paket miktarına çevrilmedi; net gramaj açık biçimde okunamadı.';
    } else if (quantity.unit !== 'g') {
      note.textContent = 'İçerik yüzdeleri paketteki kütleye çevrilmedi; net miktar hacim olarak verilmiş ve yoğunluk bilgisi yok.';
    } else if (declaredTotal > 100) {
      note.textContent = 'Ambalajda beyan edilen yüzdeler toplamı %100’ü aşıyor; tam paket gramajları hesaplanmadı.';
    } else {
      const amounts = measured.map((entry) => {
        const amount = quantity.amount * entry.declaredPercent / 100;
        const index = entries.indexOf(entry);
        return `${core.formatLayerLabel(labels[index] || entry.name)} ≈ ${formatNumber(amount)} g`;
      });
      const estimatedEntries = entries.filter((entry) => entry.declaredPercent == null
        && core.ingredientPercent(entry)?.source === 'openfoodfacts-estimate');
      if (!estimatedEntries.length) {
        const remainder = layers.find((layer) => layer.isRemainder);
        if (remainder) {
          const groupedNames = remainder.groupedIngredientNames.map((name) => {
            const index = entries.findIndex((entry) => entry.name === name);
            return labels[index] || name;
          });
          const remainderLabel = groupedNames.length
            ? `Yüzdesi belirtilmeyen içerikler (${groupedNames.join(', ')})`
            : 'Bildirilmeyen kısım';
          const remainderAmount = quantity.amount * remainder.sharePercent / 100;
          amounts.push(`${remainderLabel} ≈ ${formatNumber(remainderAmount)} g`);
        }
      }
      const estimateCaveat = estimatedEntries.length
        ? ' Open Food Facts tahminleri bu paket gramı hesabına dahil edilmedi.'
        : ' Kalan miktar katkı maddesi varsayılmaz.';
      note.textContent = `Ambalajda açıkça beyan edilen yüzdelere göre tam ${formatNumber(quantity.amount)} g pakette: ${amounts.join('; ')}.${estimateCaveat}`;
    }
    show(note, true);
  }

  function renderIngredientNutritionNote(items, packageQuantity) {
    const note = $('ingredient-nutrition-note');
    const relevantIds = new Set(['salt', 'sugars', 'fat', 'saturatedFat']);
    const reported = Array.isArray(items) ? items.filter((item) => relevantIds.has(item.id)) : [];
    if (!reported.length) {
      note.textContent = '';
      show(note, false);
      return;
    }
    const quantity = core.parsePackageQuantity(packageQuantity);
    if (!quantity) {
      note.textContent = 'Besin tablosundaki tuz, şeker ve yağ değerleri tam paket miktarına çevrilemedi; net miktar okunamadı.';
      show(note, true);
      return;
    }
    const scaled = core.scaleNutrientsToPackage(reported, packageQuantity);
    if (!scaled.length) {
      note.textContent = 'Besin tablosundaki tuz, şeker ve yağ değerleri paket toplamına çevrilemedi; 100 g/100 ml tabanı ile ürün miktarı uyuşmuyor.';
      show(note, true);
      return;
    }
    const amounts = scaled.map((item) => `${item.label} ${formatNumber(item.packageAmount)} ${item.packageUnit}`);
    const ids = new Set(scaled.map((item) => item.id));
    const caveats = ['besin tablosu toplamlarıdır, içerik gramajı değildir ve kalan paya ayrıca eklenmez'];
    if (ids.has('sugars') && Array.isArray(items) && items.some((item) => item.id === 'carbohydrates' && item.basis === (quantity.unit === 'g' ? '100g' : '100ml'))) {
      caveats.push('şekerler toplam karbonhidratın içindedir');
    }
    if (ids.has('saturatedFat') && reported.some((item) => item.id === 'fat' && item.basis === (quantity.unit === 'g' ? '100g' : '100ml'))) {
      caveats.push('doymuş yağ toplam yağın içindedir');
    }
    if (ids.has('salt')) caveats.push('tuz değeri, eklenmiş tuzun gramajını tek başına kanıtlamaz');
    const expectedBasis = quantity.unit === 'g' ? '100g' : '100ml';
    if (reported.some((item) => item.basis !== expectedBasis)) caveats.push('tabanı farklı değerler ölçeklenmedi');
    note.textContent = `Besin tablosundan, ayrı bilgi · tam ${formatNumber(quantity.amount)} ${quantity.unit} pakette: ${amounts.join('; ')}. ${caveats.join('; ')}.`;
    show(note, true);
  }

  function renderNutritionPackage(items, packageQuantity) {
    currentNutritionItems = items.slice();
    currentPackageQuantity = packageQuantity || '';
    const layers = core.buildNutritionLayers(items);
    const canvas = $('nutrition-package-canvas');
    const context = canvas.getContext('2d');
    const component = $('nutrition-package-component');
    if (!context || !layers.length) {
      show(component, false);
      updateProductVisualsVisibility();
      return;
    }

    $('nutrition-package-title').textContent = 'Besin değerleri';
    $('nutrition-package-subtitle').textContent = 'Yetişkin referans payı en düşük olan besin üstte · dikey şeffaf cam kap şeması';
    const logicalWidth = GLASS_VESSEL_LOGICAL_WIDTH;
    const logicalHeight = GLASS_VESSEL_LOGICAL_HEIGHT;
    const pixelRatio = Math.min(window.devicePixelRatio || 1, 2);
    if (canvas.width !== Math.round(logicalWidth * pixelRatio) || canvas.height !== Math.round(logicalHeight * pixelRatio)) {
      canvas.width = Math.round(logicalWidth * pixelRatio);
      canvas.height = Math.round(logicalHeight * pixelRatio);
    }
    context.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0);
    context.clearRect(0, 0, logicalWidth, logicalHeight);
    drawGlassVesselBase(context);

    const fractions = core.nutritionLayerHeightFractions(layers);
    const topLimit = GLASS_VESSEL_CONTENT_TOP;
    const bottomLimit = GLASS_VESSEL_CONTENT_BOTTOM;
    const totalHeight = bottomLimit - topLimit;
    const positions = [];
    glassVesselInteriorPath(context);
    context.save();
    context.clip();
    let top = topLimit;
    layers.forEach((layer, index) => {
      const height = totalHeight * fractions[index];
      const bottom = top + height;
      const material = NUTRITION_LAYER_MATERIALS[layer.id] || 'generic';
      const texture = NUTRITION_LAYER_TEXTURES[layer.id] || 'grain';
      const tint = NUTRITION_LAYER_TINTS[layer.id] || MATERIAL_STYLES.generic.colors[0];
      drawIngredientLayer(context, top, bottom, material, index + 1, layer.label, texture, tint);
      positions.push({ layer, top, height });
      top = bottom;
    });
    context.restore();

    glassVesselInteriorPath(context);
    context.save();
    context.clip();
    const accessibleLayers = [];
    positions.forEach(({ layer, top: layerTop, height }) => {
      const basis = layer.basis === '100ml' ? '100 ml' : '100 g';
      const amount = `${formatNumber(layer.amount)} ${layer.unit} / ${basis}`;
      const reference = `%${Math.round(layer.referencePercent)}`;
      drawIngredientLabel(context, layer.label, `${amount} · ~${reference} RI`, layerTop + height / 2, height);
      accessibleLayers.push(`${layer.label}, ${amount}, yetişkin referans alımının yaklaşık ${reference}’i`);
    });
    context.restore();
    drawGlassVesselFinish(context);
    $('nutrition-package-accessible-description').textContent = `Dikey şeffaf cam kaptaki besin katmanları yukarıdan aşağıya, yetişkin referans payı düşükten yükseğe: ${accessibleLayers.join('; ')}.`;
    $('nutrition-visual-note').textContent = 'Yalnızca bildirilen besin değerleri gösterilir. Sıralama, kcal ve gram gibi farklı birimleri karşılaştırabilmek için yetişkin referans alım yüzdesine göredir. Katman yükseklikleri, renkleri ve dokuları temsildir; gerçek besin miktarını, ürün bileşimini veya malzeme yoğunluğunu göstermez. Dikey, düz şeffaf cam kap çizimi şematiktir. Bildirilmeyen değerler gösterilmez.';
    renderNutritionPackageNote(items, packageQuantity);
    show(component, true);
    updateProductVisualsVisibility();
  }

  function renderNutritionPackageNote(items, packageQuantity) {
    const note = $('nutrition-package-note');
    const scaled = core.scaleNutrientsToPackage(items, packageQuantity);
    if (!core.parsePackageQuantity(packageQuantity)) {
      note.textContent = 'Tam paket besin miktarları hesaplanamadı; net gramaj/hacim açık biçimde okunamadı.';
      show(note, true);
      return;
    }
    if (!scaled.length) {
      note.textContent = 'Tam paket besin miktarları hesaplanamadı; ürün miktarı ile bildirilen 100 g/100 ml tabanı uyuşmuyor.';
      show(note, true);
      return;
    }
    const quantity = core.parsePackageQuantity(packageQuantity);
    const amounts = scaled.map((item) => `${item.label} ${formatNumber(item.packageAmount)} ${item.packageUnit}`);
    const keys = new Set(scaled.map((item) => item.id));
    const caveats = ['bunlar besin tablosu miktarlarıdır, doğrudan içerik gramajı değildir'];
    if (keys.has('sugars') && keys.has('carbohydrates')) caveats.push('şekerler toplam karbonhidratın içindedir');
    if (keys.has('saturatedFat') && keys.has('fat')) caveats.push('doymuş yağ toplam yağın içindedir');
    const unmatchedBasis = items.some((item) => item.basis !== (quantity.unit === 'g' ? '100g' : '100ml'));
    if (unmatchedBasis) caveats.push('farklı 100 g/100 ml tabanındaki değerler ölçeklenmedi');
    note.textContent = `Besin tablosuna göre tam ${formatNumber(quantity.amount)} ${quantity.unit} pakette: ${amounts.join('; ')}. ${caveats.join('; ')}.`;
    show(note, true);
  }

  function openManualEntry() {
    if (!activeLookup || activeLookup.kind !== 'not-found' || activeLookup.barcode !== activeBarcode || getManualProduct(activeBarcode)) return;
    $('manual-barcode').value = activeBarcode;
    $('manual-name').value = '';
    $('manual-brand').value = '';
    $('manual-quantity').value = '';
    $('manual-ingredients').value = '';
    $('manual-allergens').value = '';
    ['energy', 'fat', 'saturated-fat', 'carbohydrates', 'sugars', 'proteins', 'salt'].forEach((id) => { $(`manual-${id}`).value = ''; });
    document.querySelector('input[name="nutrient-basis"][value="100g"]').checked = true;
    $('manual-food-attested').checked = false;
    $('manual-error').textContent = '';
    show($('manual-error'), false);
    show($('not-found-card'), false);
    show($('manual-entry-card'), true);
    $('manual-name').focus();
  }

  function readManualForm() {
    const barcode = String($('manual-barcode').value || '').trim();
    const name = String($('manual-name').value || '').trim();
    const attested = $('manual-food-attested').checked;
    if (!validBarcode(barcode) || barcode !== activeBarcode) {
      throw new Error('Kayıt, son sorgulanan barkodla tam eşleşmiyor. Önce barkodu yeniden sorgula.');
    }
    if (!name) throw new Error('Ürün adını doldur.');
    if (!attested) throw new Error('Ürünün gıda olduğunu açıkça onaylamalısın.');
    if (getManualProduct(barcode)) throw new Error('Bu barkod için yerel kayıt zaten var; mevcut kayıt gösterildi.');
    if (!core.canCreateManualProduct({
      barcode,
      activeBarcode,
      activeLookup,
      productName: name,
      foodAttested: attested,
      existingProduct: false
    })) {
      throw new Error('Manuel kayıt yalnızca tam barkod için çevrimiçi eşleşme bulunmadığında açılır.');
    }

    const fields = [
      ['energy', 'manual-energy'], ['fat', 'manual-fat'], ['saturatedFat', 'manual-saturated-fat'],
      ['carbohydrates', 'manual-carbohydrates'], ['sugars', 'manual-sugars'],
      ['proteins', 'manual-proteins'], ['salt', 'manual-salt']
    ];
    const nutrition = {};
    fields.forEach(([key, id]) => {
      const raw = String($(id).value || '').trim();
      if (!raw) return;
      const amount = Number(raw);
      const max = key === 'energy' ? 1000 : 100;
      if (!Number.isFinite(amount) || amount < 0 || amount > max) throw new Error(`${$(id).previousElementSibling ? $(id).previousElementSibling.textContent : key} değeri geçerli değil.`);
      nutrition[key] = amount;
    });

    return {
      barcode,
      name,
      brand: String($('manual-brand').value || '').trim(),
      quantity: String($('manual-quantity').value || '').trim(),
      ingredientsText: String($('manual-ingredients').value || '').trim(),
      allergens: String($('manual-allergens').value || '').trim(),
      nutrition,
      nutritionBasis: document.querySelector('input[name="nutrient-basis"]:checked').value,
      attestedFood: true,
      verified: false,
      savedAt: new Date().toISOString()
    };
  }

  function saveManualForm(event) {
    event.preventDefault();
    try {
      const product = readManualForm();
      saveManualProduct(product);
      activeLookup = { kind: 'manual-found', barcode: product.barcode };
      hideResultCards();
      setStatus('Yerel kayıt bu tarayıcıya kaydedildi; ortak kataloğa gönderilmedi.');
      renderProduct(product, { manual: true, barcode: product.barcode, source: 'Kullanıcı girişi · bu tarayıcıdaki yerel depolama · doğrulanmadı.' });
    } catch (error) {
      $('manual-error').textContent = error.message || 'Kayıt yapılamadı.';
      show($('manual-error'), true);
    }
  }

  function deleteManualEntry() {
    const barcode = $('delete-manual-button').dataset.barcode;
    if (!barcode || !getManualProduct(barcode)) return;
    if (!window.confirm(`Barkod ${barcode} için bu yerel kaydı silmek istiyor musun?`)) return;
    try {
      const wasOffline = $('delete-manual-button').dataset.offline === 'true';
      removeManualProduct(barcode);
      clearProductView();
      activeBarcode = barcode;
      if (wasOffline) {
        activeLookup = { kind: 'error', barcode };
        setStatus('Yerel kayıt silindi. Çevrimiçi eşleşme doğrulanmadığı için yeni manuel kayıt açılmadı.', 'error');
      } else {
        setStatus('Yerel kayıt silindi. Barkodu yeniden sorgulayabilirsin.');
        activeLookup = { kind: 'not-found', barcode };
        showNotFound(barcode);
      }
    } catch (_error) {
      setStatus('Yerel kayıt silinemedi. Tarayıcı depolama ayarlarını kontrol et.', 'error');
    }
  }

  function toggleOriginalText() {
    const original = $('original-ingredients');
    const nextVisible = original.classList.contains('is-hidden');
    show(original, nextVisible);
    $('toggle-original-button').textContent = nextVisible ? 'Kaynak metni gizle' : 'Kaynak metni göster';
  }

  async function startCamera() {
    if (!('BarcodeDetector' in window) || !navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      setStatus('Bu tarayıcı barkod kamerayla taramasını desteklemiyor. Barkodu elle yazabilirsin.', 'error');
      return;
    }
    try {
      const requestedFormats = ['ean_13', 'ean_8', 'upc_a', 'upc_e', 'itf', 'code_128'];
      const supportedFormats = typeof BarcodeDetector.getSupportedFormats === 'function'
        ? await BarcodeDetector.getSupportedFormats()
        : requestedFormats;
      const formats = requestedFormats.filter((format) => supportedFormats.includes(format));
      if (!formats.length) throw new Error('No supported barcode formats.');
      const detector = new BarcodeDetector({ formats });
      cameraStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false });
      const video = $('camera-video');
      video.srcObject = cameraStream;
      await video.play();
      $('camera-dialog').showModal();
      $('camera-status').textContent = 'Barkodu kadrajda tut.';
      const scan = async () => {
        if (!cameraStream) return;
        try {
          const matches = await detector.detect(video);
          if (matches && matches.length) {
            const code = String(matches[0].rawValue || '').trim();
            if (validBarcode(code)) {
              closeCamera();
              $('barcode-input').value = code;
              lookupProduct(code);
              return;
            }
          }
        } catch (_error) {
          $('camera-status').textContent = 'Tarama başarısız oldu; barkodu elle yazabilirsin.';
        }
        scanFrame = window.requestAnimationFrame(scan);
      };
      scanFrame = window.requestAnimationFrame(scan);
    } catch (_error) {
      closeCamera();
      setStatus('Kameraya erişilemedi. Tarayıcı izinlerini kontrol et veya barkodu elle yaz.', 'error');
    }
  }

  function closeCamera() {
    if (scanFrame) window.cancelAnimationFrame(scanFrame);
    scanFrame = 0;
    if (cameraStream) cameraStream.getTracks().forEach((track) => track.stop());
    cameraStream = null;
    $('camera-video').srcObject = null;
    if ($('camera-dialog').open) $('camera-dialog').close();
  }

  $('lookup-form').addEventListener('submit', (event) => {
    event.preventDefault();
    const barcode = String($('barcode-input').value || '').trim();
    if (!validBarcode(barcode)) {
      clearProductView();
      setStatus('Geçerli barkod olarak 8–14 rakam gir.', 'error');
      $('barcode-input').focus();
      return;
    }
    setStatus('');
    lookupProduct(barcode);
  });
  $('open-manual-button').addEventListener('click', openManualEntry);
  $('manual-back-button').addEventListener('click', () => {
    show($('manual-entry-card'), false);
    if (activeLookup && activeLookup.kind === 'not-found') show($('not-found-card'), true);
  });
  $('manual-form').addEventListener('submit', saveManualForm);
  $('delete-manual-button').addEventListener('click', deleteManualEntry);
  $('toggle-original-button').addEventListener('click', toggleOriginalText);
  $('scan-button').addEventListener('click', startCamera);
  $('close-camera-button').addEventListener('click', closeCamera);
  $('camera-dialog').addEventListener('click', (event) => {
    if (event.target === $('camera-dialog')) closeCamera();
  });

  if ('BarcodeDetector' in window && navigator.mediaDevices && navigator.mediaDevices.getUserMedia) {
    show($('scan-button'), true);
  }
})();
