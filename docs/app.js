/* GıdAnaliz static web preview. No server-side code, account, or shared database. */
(() => {
  'use strict';

  const core = window.GidAnalizCore;
  const $ = (id) => document.getElementById(id);
  const STORAGE_SCOPE = window.location.pathname.replace(/\/index\.html$/i, '').replace(/\/+$/, '') || '/';
  const MANUAL_STORAGE_KEY = `gidanaliz.manual-products.v1:${STORAGE_SCOPE}`;
  const API_FIELDS = [
    'code', 'product_type', 'product_name', 'product_name_tr', 'brands', 'quantity',
    'categories', 'categories_tags', 'ingredients_text', 'ingredients_text_tr',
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
  let currentJarEntries = [];
  let currentJarLabels = [];
  let currentJarMode = 'none';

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
    show($('product-visuals'), false);
  }

  function updateProductVisualsVisibility() {
    const visuals = $('product-visuals');
    const hasPhoto = !$('product-image-panel').classList.contains('is-hidden');
    const hasJar = !$('jar-component').classList.contains('is-hidden');
    visuals.classList.toggle('has-photo', hasPhoto);
    visuals.classList.toggle('has-jar', hasJar);
    show(visuals, hasPhoto || hasJar);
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
    currentJarEntries = [];
    currentJarLabels = [];
    currentJarMode = 'none';
    resetProductVisuals();
    hideResultCards();
    $('ingredients-text').textContent = '';
    $('original-ingredients').textContent = '';
    $('jar-accessible-description').textContent = '';
    $('translation-note').textContent = '';
    $('toggle-original-button').textContent = 'Kaynak metni göster';
    $('nutrition-list').replaceChildren();
    $('product-meta').replaceChildren();
    show($('toggle-original-button'), false);
    show($('original-ingredients'), false);
    show($('jar-component'), false);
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
    clearProductView();
    hideResultCards();
    setStatus(`Barkod ${barcode} için tam eşleşme aranıyor…`);
    setBusy(true);

    const url = new URL(`https://world.openfoodfacts.org/api/v3/product/${encodeURIComponent(barcode)}`);
    url.searchParams.set('product_type', 'all');
    url.searchParams.set('fields', API_FIELDS);
    const controller = new AbortController();
    const timeout = window.setTimeout(() => controller.abort(), 15000);

    try {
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
        : 'Open Food Facts’e ulaşılamadı. Bağlantını kontrol edip yeniden dene; çevrimiçi sonuç doğrulanamadığı için yeni manuel kayıt eklenmedi.');
    } finally {
      window.clearTimeout(timeout);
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
    const sourceEntries = core.parseIngredients(sourceText);
    currentJarEntries = sourceEntries;
    currentJarLabels = sourceEntries.map((entry) => entry.name);
    $('ingredients-text').textContent = sourceText ? core.stripIngredientPrefix(sourceText) : 'Bu kayıtta içindekiler listesi belirtilmemiş.';
    $('translation-note').textContent = sourceText
      ? 'İçindekiler metni hazırlanıyor…'
      : 'İçindekiler bilgisi kaynağa eklenmemiş; eksik bilgi tahmin edilmez.';
    show($('product-card'), true);
    if (nutritionItems.length > 0) {
      currentJarMode = 'nutrition';
      renderNutritionJar(nutritionItems);
    } else if (sourceEntries.length > 0) {
      currentJarMode = 'ingredients';
      renderJar(sourceEntries, currentJarLabels);
    } else {
      currentJarMode = 'none';
      show($('jar-component'), false);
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
    currentJarMode = 'none';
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
    currentJarLabels = names.length ? names : currentJarEntries.map((entry) => entry.name);
    if (currentJarMode === 'ingredients' && currentJarEntries.length) renderJar(currentJarEntries, currentJarLabels);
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
    water: { colors: ['#a6d1d2', '#6fa8ac', '#d5eeee'], kind: 'liquid' },
    honey: { colors: ['#c98320', '#9b5217', '#f2b747'], kind: 'liquid' },
    herb: { colors: ['#668550', '#385639', '#9ab46b'], kind: 'herb' },
    generic: { colors: ['#cba875', '#9b7950', '#e6c99a'], kind: 'grain' }
  };
  const NUTRITION_LAYER_MATERIALS = {
    energy: 'honey',
    fat: 'oil',
    saturatedFat: 'cocoa',
    carbohydrates: 'grain',
    sugars: 'sugar',
    proteins: 'dairy',
    salt: 'salt'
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

  function jarInteriorPath(context) {
    context.beginPath();
    context.moveTo(69, 157);
    context.lineTo(277, 157);
    context.quadraticCurveTo(284, 158, 288, 174);
    context.lineTo(300, 198);
    context.lineTo(302, 442);
    context.quadraticCurveTo(302, 461, 285, 464);
    context.lineTo(61, 464);
    context.quadraticCurveTo(44, 461, 44, 442);
    context.lineTo(46, 198);
    context.lineTo(59, 174);
    context.quadraticCurveTo(63, 159, 69, 157);
    context.closePath();
  }

  function seededRandom(seed) {
    let value = seed >>> 0;
    return () => {
      value = (value * 1664525 + 1013904223) >>> 0;
      return value / 4294967296;
    };
  }

  function drawIngredientLayer(context, yTop, yBottom, material, seed, ingredientName) {
    const style = materialStyle(material, ingredientName);
    const height = Math.max(0, yBottom - yTop);
    if (height <= 0.1) return;
    const gradient = context.createLinearGradient(44, yTop, 302, yTop);
    gradient.addColorStop(0, style.colors[1]);
    gradient.addColorStop(0.12, style.colors[0]);
    gradient.addColorStop(0.78, style.colors[2]);
    gradient.addColorStop(1, style.colors[1]);
    context.fillStyle = gradient;
    context.fillRect(42, yTop, 264, height + 0.5);

    if (style.kind === 'liquid') {
      context.fillStyle = `${style.colors[0]}55`;
      context.fillRect(46, yTop, 254, Math.max(1.5, height * 0.36));
      context.beginPath();
      context.moveTo(45, yTop + Math.min(3, height / 3));
      for (let x = 45; x <= 303; x += 14) {
        context.quadraticCurveTo(x + 5, yTop - Math.min(3, height / 5), x + 12, yTop + Math.min(2, height / 5));
      }
      context.strokeStyle = `${style.colors[2]}aa`;
      context.lineWidth = 1.2;
      context.stroke();
    } else {
      const random = seededRandom(seed * 997 + Math.round(yTop * 10));
      const availableArea = 255 * height;
      const divisor = style.kind === 'powder' ? 54 : style.kind === 'bran' ? 48 : style.kind === 'crystal' ? 48 : 105;
      const count = Math.min(650, Math.floor(availableArea / divisor));
      for (let index = 0; index < count; index += 1) {
        const x = 48 + random() * 250;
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
          const x = 50 + random() * 245;
          const y = yTop + random() * height;
          context.beginPath();
          context.moveTo(x, y);
          context.lineTo(x + (random() - 0.5) * 8, y - 2 - random() * 4);
          context.stroke();
        }
      }
    }
    context.beginPath();
    context.moveTo(45, yTop + 0.5);
    context.lineTo(302, yTop + 0.5);
    context.strokeStyle = 'rgba(79, 65, 43, 0.2)';
    context.lineWidth = 1;
    context.stroke();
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

  function drawIngredientLabel(context, label, percent, centerY, layerHeight) {
    const compact = layerHeight < 30;
    const fontSize = Math.min(13, Math.max(compact ? 6 : 8.5, layerHeight * (compact ? 0.34 : 0.24)));
    const lineHeight = fontSize * 1.15;
    const maxTextWidth = 194;
    const displayName = core.formatJarLabel(label);
    const inlinePercent = compact && percent ? ` · ${percent}` : '';
    const separatePercent = Boolean(percent) && !compact;
    const verticalPadding = compact ? Math.max(1, Math.min(2, layerHeight * 0.08)) : 4;
    context.save();
    context.textAlign = 'center';
    context.textBaseline = 'middle';
    context.font = `700 ${fontSize}px system-ui, sans-serif`;
    const nameLines = wrapCanvasText(
      context,
      `${displayName}${inlinePercent}`,
      maxTextWidth - 16,
      !compact && layerHeight > 50 ? 2 : 1
    );
    const nameWidth = Math.max(...nameLines.map((line) => context.measureText(line).width), 0);
    let percentSize = 0;
    let percentWidth = 0;
    if (separatePercent) {
      percentSize = Math.max(7.5, fontSize * 0.77);
      context.font = `600 ${percentSize}px system-ui, sans-serif`;
      percentWidth = context.measureText(percent).width;
    }
    const contentWidth = Math.max(nameWidth, percentWidth);
    const badgeWidth = Math.min(maxTextWidth, Math.max(62, contentWidth + 16));
    const contentHeight = nameLines.length * lineHeight + (separatePercent ? percentSize * 1.25 + 2 : 0);
    const badgeHeight = contentHeight + verticalPadding * 2;
    const x = 173 - badgeWidth / 2;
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
    nameLines.forEach((line, index) => context.fillText(line, 173, firstBaseline + index * lineHeight, badgeWidth - 12));
    if (separatePercent) {
      context.fillStyle = '#48674f';
      context.font = `600 ${percentSize}px system-ui, sans-serif`;
      context.fillText(percent, 173, y + badgeHeight - percentSize * 0.72 - verticalPadding * 0.65, badgeWidth - 12);
    }
    context.restore();
  }

  function percentLabel(value) {
    return `${formatNumber(value)}%`;
  }

  function renderJar(entries, labels) {
    $('jar-title').textContent = 'İçerik kavanozu';
    $('jar-subtitle').textContent = 'Her içerik adı kendi katmanının üzerinde gösterilir';
    const canvas = $('jar-canvas');
    const context = canvas.getContext('2d');
    if (!context || !entries.length) {
      show($('jar-component'), false);
      return;
    }
    const logicalWidth = 346;
    const logicalHeight = 517;
    const pixelRatio = Math.min(window.devicePixelRatio || 1, 2);
    if (canvas.width !== Math.round(logicalWidth * pixelRatio) || canvas.height !== Math.round(logicalHeight * pixelRatio)) {
      canvas.width = Math.round(logicalWidth * pixelRatio);
      canvas.height = Math.round(logicalHeight * pixelRatio);
    }
    context.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0);
    context.clearRect(0, 0, logicalWidth, logicalHeight);

    const layers = core.buildJarLayers(entries);
    const fractions = core.jarHeightFractions(layers);
    const topLimit = 160;
    const bottomLimit = 462;
    const totalHeight = bottomLimit - topLimit;
    const accessibleLayers = [];
    const layerPositions = [];
    jarInteriorPath(context);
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

    jarInteriorPath(context);
    context.save();
    context.clip();
    layerPositions.forEach(({ layer, index, top, height }) => {
      const originalIndex = entries.indexOf(layer.ingredient);
      const label = core.formatJarLabel(labels[originalIndex] || layer.ingredient.name);
      const percent = layer.hasDeclaredPercent ? percentLabel(layer.ingredient.declaredPercent) : '';
      drawIngredientLabel(context, label, percent, top + height / 2, height);
      accessibleLayers.push(percent ? `${label}, ${percent}` : `${label}, oran belirtilmedi`);
    });
    context.restore();
    $('jar-accessible-description').textContent = `Kavanoz katmanları alttan üste: ${accessibleLayers.join('; ')}.`;

    const measuredCount = layers.filter((layer) => layer.hasDeclaredPercent).length;
    const unmeasuredCount = layers.length - measuredCount;
    const declaredTotal = layers.reduce((sum, layer) => sum + (layer.ingredient.declaredPercent || 0), 0);
    let note = '';
    if (measuredCount && declaredTotal === 0) {
      note = unmeasuredCount
        ? 'Yüzde belirtilmeyen ve yüzde değeri sıfır olan katmanlar eşit, temsili yüksekliktedir; miktar ölçeği değildir.'
        : 'Kaynakta verilen yüzdelerin toplamı sıfır; görünüm yalnızca katmanları ayırt etmek içindir ve miktar ölçeği değildir.';
    } else if (unmeasuredCount && measuredCount) {
      note = 'Oranı etikette belirtilmeyen katmanlar yalnızca görsel düzen için eşit ve temsili yüksekliktedir; ölçü değildir. Yüzdesi verilen katmanlar kendi aralarında orantılıdır.';
    } else if (unmeasuredCount) {
      note = 'Etikette yüzdeler belirtilmediği için katman yükseklikleri eşit ve temsili gösterilir; gerçek miktar veya oran anlamına gelmez.';
    } else {
      note = 'Yalnızca etikette açıkça belirtilen yüzdeler kullanılır. Katmanlar alttan üste küçükten büyüğe sıralanır.';
    }
    $('jar-note').textContent = note;
    show($('jar-component'), true);
  }

  function renderNutritionJar(items) {
    const layers = core.buildNutritionJarLayers(items);
    const canvas = $('jar-canvas');
    const context = canvas.getContext('2d');
    if (!context || !layers.length) {
      show($('jar-component'), false);
      return;
    }

    $('jar-title').textContent = 'Besin değerleri kavanozu';
    $('jar-subtitle').textContent = 'Yetişkin referans payı en düşük olan besin üstte';
    const logicalWidth = 346;
    const logicalHeight = 517;
    const pixelRatio = Math.min(window.devicePixelRatio || 1, 2);
    if (canvas.width !== Math.round(logicalWidth * pixelRatio) || canvas.height !== Math.round(logicalHeight * pixelRatio)) {
      canvas.width = Math.round(logicalWidth * pixelRatio);
      canvas.height = Math.round(logicalHeight * pixelRatio);
    }
    context.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0);
    context.clearRect(0, 0, logicalWidth, logicalHeight);

    const fractions = core.nutritionJarHeightFractions(layers);
    const topLimit = 160;
    const bottomLimit = 462;
    const totalHeight = bottomLimit - topLimit;
    const positions = [];
    jarInteriorPath(context);
    context.save();
    context.clip();
    let top = topLimit;
    layers.forEach((layer, index) => {
      const height = totalHeight * fractions[index];
      const bottom = top + height;
      const material = NUTRITION_LAYER_MATERIALS[layer.id] || 'generic';
      drawIngredientLayer(context, top, bottom, material, index + 1, layer.label);
      positions.push({ layer, top, height });
      top = bottom;
    });
    context.restore();

    jarInteriorPath(context);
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
    $('jar-accessible-description').textContent = `Besin kavanozu katmanları yukarıdan aşağıya, yetişkin referans payı düşükten yükseğe: ${accessibleLayers.join('; ')}.`;
    $('jar-note').textContent = 'Yalnızca bildirilen değerler gösterilir. Sıralama, kcal ve gram gibi farklı birimleri karşılaştırabilmek için yetişkin referans alım yüzdesine göredir. Katman yükseklikleri okunabilirlik için temsili olup gerçek ürün bileşimini veya oranını göstermez.';
    show($('jar-component'), true);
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
