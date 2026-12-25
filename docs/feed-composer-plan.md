# Feed Composer v2: Tam Ekran Gönderi Yazma (Yalnızca UI)

Tarih: 2026-12-25 · Durum: **plan (uygulanmadı, kararlar bekleniyor)**

## 0. Bağlam ve sınırlar

- Kirito `kurozora-web`'de feed composer'ı yeniden yazıyor. Yeni hali **kurozora.app'te canlı ama hiçbir repoda yok**: ne yerel `kurozora-web`'de ne `upstream/master`'da (son feed commit'i 2026-12-15, `884f97400`). Aşağıdaki web davranışları canlı sitenin derlenmiş kodundan (`composer()` Alpine bileşeni ve `markdown-*.js`) çıkarıldı.
- API v1 hâlâ eski sözleşmede. `PostFeedRequest` yalnızca `content`/`body`, `parent_id`, `is_nsfw`, `is_spoiler`, `is_reply` ve `is_reshare` kabul ediyor. **Anket, etiket (`mentions`), resim eki, GIF araması ve sticker/emoji kataloğu için mobil API yok.**
- Bu yüzden iş **yalnızca UI**. Backend'e bağlı her parça bir arayüzün (`interface`) arkasında duracak. Sahte başarı ya da "demo modu" olmayacak (AGENTS.md §6.11). Gerçekten gönderilemeyen bir şey varsa bunu dürüstçe söyleyeceğiz.
- İlham kaynakları: X (FAB → tam ekran composer, altta araç çubuğu, sayaç halkası) ve Discord (GIF/Sticker/Emoji ifade seçicisi). Discord tarafında en yakın açık kaynak örnek, `references/stoat` altındaki Stoat (eski Revolt). Kodda mümkün olduğunca `references/` altındaki uygulamalardan uyarlama yapacağız (§2).

---

## 1. Web'deki yeni composer: hedef davranış

| Özellik | Web davranışı (canlı) | Android'de bugün |
| :--- | :--- | :--- |
| Editör | `contenteditable`, yazarken markdown işliyor (işaretler soluk renkte görünüyor), geri al/yinele, `localStorage` taslak (yanıtlarda `parentID` başına ayrı) | Düz `BasicTextField`, feed listesinin içinde gömülü |
| Biçim araç çubuğu | B `**`, I `_`, U `__`, S `~~`, kod `` ` `` (çok satırda ```` ``` ````), liste `- `, yapılacaklar listesi `- [ ] `, tablo (2 sütun şablonu), link `[metin](url)` | Yok |
| Yalnızca kısayolla | vurgulama `==`, spoiler `\|\|`, üst simge `^`, alt simge `~` | Yok |
| Akıllı Enter | Listede bir sonraki madde işaretini ekliyor; boş maddede listeden çıkıyor; numaralı listede +1 | Yok |
| Sticker | 24 Kuro-chan, `:kurochan-<id>:`, alt yazı ve emoji etiketiyle aranabiliyor | Yok (ama **aynı 24 sticker `assets/stickers/kurochan/` içinde paketli**) |
| Özel emoji | 40 One Piece emojisi (APNG + statik PNG), `:one-piece-emoji-NN:` | Yok (yalnızca sunucuda) |
| Standart emoji | 7 kategori: Smileys 75, Gestures 29, Hearts 19, Animals 40, Food 40, Activities 25, Symbols 29 | Yok |
| GIF | Favoriler, Trend ve 8 kategori (wave, hug, pat, kiss, dance, cry, blush, laugh), 400 ms gecikmeli arama, sonsuz kaydırma, en fazla 4 GIF; mesajın sonuna URL satırı olarak ekleniyor; 2–4 GIF galeri olarak gösteriliyor | Yok |
| Anket | 2 zorunlu + 2 isteğe bağlı seçenek, her biri en fazla 25 karakter, aynı seçenek iki kez olamaz; süre 1 sa / 6 sa / 12 sa / **1 gün** / 3 gün / 7 gün (dakika olarak gönderiliyor) | Yok |
| Etiket | `@kullanıcı`; `[[…]]`, `『…』`, `《…》` ile katalog öğesi (Anime, Manga, Game, Character, Person, Studio, Song); `#hashtag` | Yok |
| Resim eki | Kodda var (`attachments`, en fazla 4), web arayüzünde henüz görünmüyor | Yok |
| Sayaç | 280 / 500 (Pro) / 1000 (abone); markdown işaretleri ve satır sonları sayılmıyor, `:token:` 1 sayılıyor, metin UTF-16 birimiyle sayılıyor (👍 = 2), link'in hem metni hem adresi sayılıyor, `[[…]]` hiç sayılmıyor | `content.length` (yanlış sayar) |
| NSFW / Spoiler düğmesi | **Yok** (spoiler artık metin içinde `\|\|…\|\|`) | Var |

---

## 2. Referans eşlemesi (ağırlıklı kaynak)

Lisans: Kurozora GPLv3. Heron, mihon, tivi, nowinandroid ve ImageToolbox Apache-2.0; Primal MIT; AniHyou, Metrolist ve Seal GPLv3. Bunlardan kod uyarlanabilir; uyarlanan her dosyanın başına kaynak ve lisans notu eklenecek.

**Stoat AGPL-3.0.** GPLv3 §13 birleştirmeye izin verse de kopyalanan dosyalar AGPL olarak kalır ve uygulamaya ek koşul getirir. Bu yüzden Stoat'tan **dosya ya da kod bloğu kopyalanmayacak**. Yaklaşım ve davranış incelenip kod sıfırdan yazılacak (Karar K11).

| İhtiyaç | Kaynak | Ne alıyoruz |
| :--- | :--- | :--- |
| Tam ekran composer iskeleti | `heron/feature/compose/.../di/Bindings.kt` (Route), `ComposeScreen.kt` | Üst bar + içerik + **IME üstünde alt araç çubuğu** (`imePadding` + navigation bar inset), avatar + metin satırı (`AuthorAndPost`), metin uzadıkça imleci görünür tutma (`BringIntoViewRequester`), ilk açılışta odaklanma |
| FAB | `heron/ui/scaffold/.../PaneFab.kt`, `feature/home/.../Bindings.kt` | Kaydırınca daralan ExtendedFAB (`expanded = isBottomNavOffsetNearOrigin`), oturum açık değilse "Giriş yap" FAB'ı, shared element ile composer'a geçiş |
| Çıkışta taslak diyaloğu | `heron/.../Bindings.kt` (`NavigationBackHandler` + `SimpleDialog`) | İçerik varsa geri tuşunda "Taslak kaydet / At / Düzenlemeye devam" |
| Taslak listesi | `heron/feature/compose/drafts/DraftsSheetState.kt` | Alttan açılan sheet, kart listesi, silme, boş durum |
| Alt araç çubuğu ve sayaç | `heron/.../ui/ComposePostBottomBar.kt` | İkon sırası, limit dolunca soluklaşma, **`TextCircularProgress`** (sona yaklaşınca kalınlaşan, kırmızıya dönen halka) |
| Medya önizlemesi | `heron/.../ui/MediaUpload.kt`, `MediaAltTextSheetState.kt` | `FlowRow` grid, sağ üstte kaldır düğmesi, sağ altta "+ALT" hapı, `animateBounds`, alt metin sheet'i |
| Medya seçici | `primal/.../core/compose/ImportPhotosIconButton.kt`, bizdeki `ProfileImageStudioSheet.kt` | `PickMultipleVisualMedia(maxItems = 4)` (Photo Picker, izin gerektirmiyor) |
| **Klavye ⇄ ifade paneli** | **`stoat/.../screens/chat/views/channel/ChannelScreen.kt`** ("Keyboard height handling"), `ChannelScreenViewModel.keyboardHeight`, `ChannelScreenPlatform.android.kt` *(yalnızca yöntem)* | `WindowInsets.imeAnimationTarget` ile son klavye yüksekliğini kalıcı kaydetme (varsayılan ~900px); geçiş sırasında alt boşluğu `max(panel, ime)` ile sabit tutarak zıplamayı önleme; GIF sekmesinde panelin ekran oranına uzaması; sürükle + fling ile genişleme; yükseklik çok azsa panel yerine açılır menü |
| **İfade paneli düzeni** | **`stoat/.../composables/emoji/ComposerPicker.kt`** *(yalnızca yöntem)* | Üstte `SecondaryTabRow` + ikonlu sekmeler, sekme değişince arama odağını bırakma, haptic geri bildirim |
| **Emoji seçici** | **`stoat/.../composables/emoji/EmojiPicker.kt`**, `internals/EmojiImpl.kt`, `EmojiFavourites.kt` *(yalnızca yöntem)*; `ImageToolbox/.../EmojiSelectionSheet.kt` | Tek düz liste + kategori aralıkları (`categorySpans`), kaydırdıkça kendini güncelleyen kategori şeridi, favoriler, sık kullanılanlar, ten rengi menüsü, özel emoji bölümü (Stoat'ta "sunucu emojileri", bizde Kuro-chan/One Piece), arama. ImageToolbox'tan genişliğe göre sütun hesabı |
| GIF seçici | **`stoat/.../composables/gifbox/GifPicker.kt`**, `GifPickerState.kt`, `GifFavourites.kt` *(yalnızca yöntem)*; `heron/feature/compose/gifs/*` | Stoat: kategori karoları, favoriler, arama ↔ kategorilere dönüş, uzun basma, hata durumunda tekrar deneme. Heron: `LazyVerticalStaggeredGrid` (`Adaptive(100.dp)`), boş durum, sayfalama ve durum makinesi (`Search`, `SelectCategory`, `Tile`) |
| Klavye alanında galeri | `stoat/.../composables/generic/InlineMediaPicker.kt` *(yalnızca yöntem)* | Telegram/Discord gibi klavye alanında açılan galeri; Faz 5 için Photo Picker'a alternatif (Karar K12) |
| Anket editörü | `primal/.../editor/ui/poll/PollEditorSection.kt`, `PollChoiceField.kt`, `NoteEditorContract.PollEditorState` | Seçenek alanları, seçenek ekle/sil, "Anketi kaldır", geçerlilik kontrolü (`isPublishEnabled`). Süre için web'deki 6 hazır değer çip olarak (Primal'in gün/saat/dakika seçicisi yerine) |
| Etiket önerileri | `primal/.../editor/ui/UserTaggingUtils.kt`, `NoteUserTaggingLazyColumn.kt`; `heron` `ProfileSearchResults` | İmleçten geriye doğru tetik tespiti, boşluk gelince modu kapatma, etiketlenen metni renklendirme |
| Yanıt bağlamı | `primal/.../NoteEditorScreen.kt` `ReplyToNote` | Yanıtlanan mesaj + avatarlar arasında bağlantı çizgisi |
| Yapıştırma | `primal/.../NoteEditorPasteHelper.kt` | Yapıştırılan link/metni normalleştirme |

Referanslarda **olmayan** ve bizim tasarlayacağımız parçalar: sticker sekmesi (Stoat'ta yok), yazarken markdown biçimleme, `:token:` gösterimi, `[[…]]` katalog etiketleri. Klavyenin yerine açılan panel Stoat'ta var; ama AGPL yüzünden onu da kendimiz yazacağız.

---

## 3. Hedef deneyim (UX)

### 3.1 Giriş noktaları
- **Feed:** Sağ altta ExtendedFAB ("Gönderi" + kalem ikonu). Aşağı kaydırınca ikona daralıyor, yukarı kaydırınca genişliyor. Alt navigasyonun ve müzik çubuğunun üstünde duruyor. Misafirde "Giriş yap" gösteriyor (heron gibi).
- **Mevcut gömülü composer** feed listesinden kalkıyor (Karar K2).
- **Yanıtla / Alıntıla / Düzenle** (feed, thread modalı, profil): aynı tam ekran composer açılıyor; üstte yanıtlanan ya da alıntılanan mesaj gösteriliyor.
- **Thread modalındaki yanıt çubuğu:** dokununca tam ekran composer'ı açıyor (Karar K3).

### 3.2 Tam ekran composer düzeni (telefon)
```
┌───────────────────────────────────────────┐
│ ✕   Taslaklar              [ Gönder ]     │  ← üst bar
├───────────────────────────────────────────┤
│ (yanıtlanan mesaj + bağlantı çizgisi)     │
│ 🟣  Ne düşünüyorsun?                       │
│     **metin** yazarken biçimleniyor…      │
│     [resim][resim][gif]  (ALT, ✕)         │
│     ┌ Anket ─────────────────────────┐    │
│     │ Seçenek 1 / 2 / + Seçenek ekle │    │
│     │ [1sa][6sa][12sa][1g][3g][7g] ✕ │    │
│     └────────────────────────────────┘    │
│     (etiket öneri listesi, imleç altında) │
├───────────────────────────────────────────┤
│ Aa │ 🖼  GIF  😊  📊  @        ◔ 214        │  ← IME üstünde araç çubuğu
│ B I U S <> • ☑ ⊞ 🔗 ‖ ==   (Aa açıkken)   │
├───────────────────────────────────────────┤
│        klavye  ⇄  ifade paneli            │
└───────────────────────────────────────────┘
```
- **Üst bar:** Kapat (içerik varsa taslak diyaloğu), "Taslaklar" (taslak varsa), "Gönder" düğmesi. Düğme dolgulu (filled), geçersizse soluk.
- **Gönder düğmesinin durumu:** Sayaç limiti aşıldıysa, geçersiz bir anket varsa ya da **backend'in henüz desteklemediği bir ek** varsa (resim, anket) pasif kalıyor ve altında neden gönderilemediği yazıyor.
- **Alt araç çubuğu:**
  - **Aa:** İkinci bir biçim satırını açıp kapatıyor.
  - **Resim:** En fazla 4 resim. GIF ile birlikte toplam 4'ü geçemiyor.
  - **GIF, Emoji/Sticker:** İfade panelini ilgili sekmede açıyor.
  - **Anket:** Anket kartını ekliyor ya da kaldırıyor.
  - **@:** Metne `@` ekleyip etiket önerilerini açıyor.
  - **Sayaç halkası:** Kalan karakter sayısını gösteriyor.
- **Biçim satırı:** Web'deki araç çubuğuyla aynı, artı spoiler ve vurgulama. Metin seçiliyse seçimi sarıyor, seçim yoksa işaretleri ekleyip imleci ortaya koyuyor.
- **Önizleme:** Üst barda bir "Önizleme" sekmesi (Karar K5). İçeriği feed kartının kullandığı aynı renderer ile gösteriyor; sticker ve emoji görsel olarak, spoiler gizli olarak görünüyor.

### 3.3 İfade paneli (Discord tarzı)
- **Açılış:** Emoji/GIF düğmesine basınca klavye kapanıyor ve panel **son klavye yüksekliğinde** (yoksa 320dp) açılıyor. Böylece ekran zıplamıyor.
- **Klavyeye dönüş:** Metin alanına dokununca panel kapanıyor, klavye geri geliyor.
- **Tam ekran:** Tutamaçtan yukarı çekince panel ekranın ~%90'ına genişliyor.
- **Sekmeler (üstte, Discord sırası):** GIF · Sticker · Emoji. Altında arama alanı.
- **Emoji sekmesi:**
  - Kategori ikonlarından oluşan bir şerit; dokununca ilgili bölüme kaydırıyor, grid kaydırıldıkça aktif kategoriyi takip ediyor (Stoat).
  - Bölümler: Favoriler, Sık kullanılanlar, Kurozora özel emojileri, sonra standart kategoriler. Her bölümün yapışkan bir başlığı var.
  - Arama alanının yanında ten rengi seçimi (Stoat). Seçim hesap başına hatırlanıyor.
  - Uzun basınca favorilere ekleme/çıkarma ve önizleme.
  - Uzun basınca altta önizleme çıkıyor: büyük görsel + `:token:`. Bu, web'deki `glyphPreview`'in mobil karşılığı.
  - "Hareketi azalt" ayarı açıksa statik görsel kullanılıyor.
- **Sticker sekmesi:** 3 sütunlu grid, Kuro-chan paketi, arama (başlık, alt yazı, emoji etiketi), son kullanılanlar. Uzun basınca büyük önizleme.
- **GIF sekmesi:**
  - Arama yokken Favoriler, Trend ve 8 kategori 2 sütunlu kartlar halinde.
  - Arama ya da kategori seçilince staggered grid.
  - Uzun basınca favorilere ekleme/çıkarma.
  - En fazla 4 GIF; seçilenler composer'da medya önizlemesi olarak görünüyor.
- **Ekleme davranışı:**
  - Emoji/sticker imlece ekleniyor: Unicode emoji karakter olarak, özel emoji ve sticker `:token:` olarak.
  - Panel açık kalıyor, art arda seçim yapılabiliyor (Discord gibi).
  - GIF seçimi paneli kapatıyor.

### 3.4 Yazarken biçimleme
- **Yöntem:** `TextFieldState` + `OutputTransformation` içinde `TextFieldBuffer.addStyle(...)`. Compose 1.10.2'de var, doğrulandı. Metin değişmiyor, sadece stil ekleniyor. Bu yüzden imleç ve seçim kaymıyor.
- **Görünüm:**
  - **Biçim işaretleri:** `**`, `_` gibi işaretler soluk renkte, içerik ise biçimli görünüyor.
  - **Etiket, hashtag ve link:** `@kullanıcı`, `#etiket` ve linkler tint renginde gösteriliyor.
  - **Spoiler:** Arka planı karartılıyor.
  - **`:token:`:** İçeride resim gösterilemiyor, çünkü `InlineTextContent` metin alanında çalışmıyor. Bu yüzden token tint renginde gösteriliyor. Görsel karşılığı önizlemede ve panelin önizleme şeridinde görünüyor (Karar K4).
- **Kısayollar:** Donanım klavyesinde Ctrl+B/I/U/S/`/=/~/^ (web'deki `handleShortcuts` ile aynı). Ctrl+Z / Ctrl+Shift+Z için `TextFieldState.undoState` kullanılıyor.
- **Akıllı Enter:** `InputTransformation` ile. Listede bir sonraki madde işaretini ekliyor, boş maddede listeyi bitiriyor, numaralı listede sayıyı 1 artırıyor.
- **Gboard içeriği:** `Modifier.contentReceiver` ile klavyenin GIF ve sticker'ları da alınıyor (`image/gif`, `image/webp`, `image/png`). Gelen içerik resim eki olarak ekleniyor.

---

## 4. Mimari

### 4.1 Paketler (yeni)
```
ui/screens/feed/compose/
  FeedComposerScreen.kt          // tam ekran iskelet (üst bar, içerik, alt bar, insets)
  FeedComposerViewModel.kt       // durum, eylemler, gönderim
  FeedComposerState.kt           // ComposerDraft, mod, ekler, anket, öneriler
  FeedComposerFab.kt             // daralan ExtendedFAB
  components/
    ComposerTextField.kt         // TextFieldState + Output/InputTransformation + contentReceiver
    ComposerToolbar.kt           // ana çubuk + "Aa" biçim satırı + sayaç halkası
    ComposerMediaGrid.kt         // resim/GIF önizlemesi, kaldır, ALT
    ComposerPollEditor.kt        // anket kartı
    ComposerMentionSuggestions.kt
    ComposerReplyContext.kt      // yanıtlanan/alıntılanan mesaj
    ComposerLinkDialog.kt
    ComposerDraftsSheet.kt
    ComposerDiscardDialog.kt
  expression/
    ExpressionPanel.kt           // klavyeyle yer değiştiren panel + sürükleme
    ExpressionPanelState.kt      // klavye yüksekliği hafızası, açık sekme, genişleme
    EmojiTab.kt  StickerTab.kt  GifTab.kt
    ExpressionPreviewStrip.kt
core/feed/
  markdown/FeedMarkdownParser.kt   // web markdown.js'in saf Kotlin karşılığı (token ağacı)
  markdown/FeedMarkdownStyler.kt   // editör stilleri (OutputTransformation girdisi)
  markdown/FeedCharCounter.kt      // web sayım kuralları
  editing/MarkdownEditOps.kt       // sarma, liste, tablo, link, akıllı Enter (saf fonksiyonlar)
  mentions/MentionTriggerDetector.kt
  glyphs/GlyphCatalog.kt           // interface + BundledKuroChanGlyphSource
  glyphs/UnicodeEmojiCatalog.kt    // 7 kategori (web listesiyle aynı)
  glyphs/RecentGlyphStore.kt       // hesap başına son kullanılanlar
  gifs/GifSource.kt                // interface (search/trending/favorites); şimdilik Unavailable
  drafts/FeedDraftStore.kt         // hesap başına, KeyValueStore üzerinde JSON
  capabilities/ComposerCapabilities.kt // backend neyi destekliyor (§4.3)
```

### 4.2 Durum modeli (özet)
```kotlin
data class FeedComposerState(
    val mode: ComposerMode,                 // NEW, REPLY, QUOTE, EDIT
    val target: FeedMessage?,               // yanıtlanan/alıntılanan/düzenlenen
    val text: TextFieldState,               // ViewModel'de tutuluyor
    val charCount: Int, val charLimit: Int, // FeedCharCounter + FeedMessage.maxCharacterLimit
    val media: List<ComposerMedia>,         // Photo(uri, alt) | Gif(url, previewUrl, w, h), en fazla 4
    val poll: PollDraft?,                   // options(4), durationMinutes ∈ {60,360,720,1440,4320,10080}
    val mentions: List<MentionRef>,         // {type, id} (web'deki mentions dizisiyle aynı)
    val suggestions: MentionSuggestionsState,
    val draftId: String?,
    val isPosting: Boolean, val error: String?,
    val blockers: List<ComposerBlocker>,    // gönderimi engelleyen, kullanıcıya gösterilen nedenler
)
```

### 4.3 Backend bilinmezliğiyle başa çıkma
- `ComposerCapabilities` bugün `text = true`, `markdown = true`, `glyphTokens = true`, `gifUrls = false`, `images = false`, `polls = false`, `mentions = false` döndürüyor. Backend netleşince sadece burası ve SDK değişecek.
- **Bugün gerçekten gönderilebilenler:** Metin, markdown, `:token:` emoji/sticker ve elle yazılmış `@`/`#`. Bunların hepsi düz `content` içinde gidiyor; web zaten bunları gösteriyor. Mevcut `postFeedMessage`/`updateFeedMessage` kullanılıyor.
- **Arayüzde var ama gönderilemeyenler:** Resim, anket, GIF araması. Gönder düğmesi pasif olup nedeni yazıyor (örn. "Anketler yakında Android'de"). Sahte başarı yok.
- **GIF araması:** `GifSource` arayüzünün bugün yalnızca `UnavailableGifSource` uygulaması var. GIF sekmesi dürüst bir boş durum gösteriyor. Önizlemelerde ve testlerde `FakeGifSource` kullanılıyor (yalnızca `test` ve `@Preview` içinde).
- **One Piece emojileri:** Katalog sunucuda. `GlyphCatalog` arayüzü uzak bir kaynağa hazır. Bugün yalnızca paketli Kuro-chan ve Unicode emojiler gösteriliyor.
- **Etiket önerileri:** Web'in `/feed/mentions/search` rotası mobil API'de yok. Ama mevcut SDK aramaları kullanılabilir: `@` için kullanıcı araması, `[[` için `KKSearchType` ile katalog araması. Bunlar gerçek veri. `mentions:[{type,id}]` bilgisi metinde tutuluyor ama API kabul edene kadar gönderilmiyor (Karar K7).

### 4.4 Composer'ın nerede çalışacağı (Karar K1)
1. **Shell overlay** (lyrics overlay ve lightbox ile aynı yöntem; `appState.feedComposerRequest`). Feed, profil, detay ve thread modalı gibi her yerden açılabiliyor. FAB'tan tam ekrana container-transform ile geçiyor. Geri tuşu sırasına ekleniyor (`lyrics → composer → search → drawer → pop`). Yönlendirmesi en kolay olan seçenek bu.
2. **Route** (`/feed/compose`). Router'ın geri yığını ve durum kaydı bedava geliyor, ama web'de karşılığı olmayan bir URL oluyor ve deep link izin listesine dokunmak gerekiyor.

**Öneri:** 1 (overlay). Router "web ile birebir URL" kuralını koruyor. Composer'ı gerçek bir sayfa değil, modal bir görev gibi ele almış oluyoruz (X de böyle). Süreç ölümüne karşı taslak deposu yeterli.

### 4.5 Geniş ekran
- **Genişlik ≥ 840dp:** Tam ekran yerine ortalanmış bir `Dialog` (yaklaşık 600×720dp, X web'deki gibi).
- **İfade paneli:** Bu durumda klavyenin yerine açılmıyor, düğmenin yanında açılan bir popover oluyor (web'deki 384×384 panel gibi).

---

## 5. Fazlar

Her faz kendi içinde derlenir ve test edilir. Fazlar ayrı commit'ler olacak.

**Faz 0: Kararlar ve küçük deneme**
- Bu belgedeki kararlar (§7) netleşecek.
- 1 günlük bir deneme ile şunlar doğrulanacak:
  - (a) `OutputTransformation.addStyle` ile yazarken biçimleme performansı (1000 karakterde).
  - (b) Klavyeyle panel arasında geçerken ekranın zıplamaması, API 26 ile 35 arasında. Stoat'ın yöntemiyle: `imeAnimationTarget` ile yükseklik hafızası ve geçişte `max(panel, ime)` alt boşluk.
  - (c) Coil 3 ile animasyonlu WebP ve APNG'nin gridde performansı. APNG desteği API seviyesine bağlı olabilir; desteklenmiyorsa statik PNG'ye düşülecek.

**Faz 1: Saf Kotlin temel (UI yok)** ✅ *(2026-12-25: `core/feed/{markdown,editing,mentions,poll}`, 30 test; beklenen değerler sitedeki `window.markdown`'dan alındı)*
- `FeedMarkdownParser`: web `markdown.js` kurallarının birebir karşılığı.
  - Satır içi: kalın, italik `*`/`_`, altı çizili, üstü çizili, vurgulama, spoiler, üst simge, alt simge, kod, `:emoji:`, aday etiket, link, URL, `@`, `#`.
  - Blok: kod bloğu, tablo (hizalamalı), madde ve numaralı liste, yapılacaklar.
  - 2–4 resim URL'si yan yanaysa galeri.
- `FeedCharCounter`: işaretler sayılmıyor, emoji 1 sayılıyor.
- `MarkdownEditOps`: `wrap`, `toggleList`, `insertTable`, `insertLink`, `insertBlock`, `smartNewline`.
- `MentionTriggerDetector`: web'deki üç düzenli ifadenin karşılığı.
- `PollDraft` doğrulaması.
- **Testler:** Web'den alınmış örnek metinlerle karşılaştırmalı JVM testleri.

**Faz 2: Composer iskeleti, FAB ve modlar**
- `FeedComposerViewModel` (dispatcher enjekte edilecek, testlerde `track(...)`).
- Overlay host, FAB (kaydırınca daralan), container-transform geçişi.
- Üst bar, alt araç çubuğu iskeleti, sayaç halkası (heron).
- Yanıt bağlamı (primal), dört mod, mevcut gönderim yolunun yeni ekrana taşınması.
- Gömülü composer'ın feed'den kaldırılması.

**Faz 3: Editör** ✅ *(2026-12-25: `TextFieldState` yerine durum ViewModel'de saf Kotlin `ComposerText` olarak tutuldu, stil `VisualTransformation` ile uygulandı; böylece geri al/yinele, akıllı Enter ve biçim komutları JVM testleriyle doğrulanıyor. Gboard `contentReceiver` Faz 5'e kaldı.)*
- `ComposerTextField`: `TextFieldState`, yazarken biçimleme, akıllı Enter, donanım kısayolları, geri al/yinele.
- "Aa" biçim satırı, link diyaloğu, yapıştırma normalleştirme.
- Önizleme sekmesi (Faz 1 parser'ı + basit bir Compose renderer).

**Faz 4: İfade paneli (Discord tarzı)** ✅ *(2026-12-25: emoji listesi sitedeki `window.emojiCategories`'ten üretildi (7 kategori, 257 emoji), sticker'lar webdeki `kurochan-*` token'larıyla birebir; arama kuralları webdekiyle aynı. Son kullanılanlar hesap bazında `SettingsManager`'da. Web'de olmayan ten rengi ve emoji favorileri eklenmedi; Compose grid'de yapışkan başlık olmadığından kategori şeridi + bölüm başlıkları kullanıldı. Sürükleyerek genişletme yapılmadı. GIF araması sunucuda (`$wire.searchGifs`) ve API'de karşılığı yok: sekme dürüst bir "henüz yok" mesajı gösteriyor, `GifSource` arayüzü hazır. One Piece özel emojileri yalnızca sunucuda olduğundan gösterilmiyor.)*
- Panel altyapısı (klavye yüksekliği hafızası, yer değiştirme, sürükleyerek genişletme): Stoat yöntemiyle, sıfırdan yazılarak.
- Sticker sekmesi (paketli Kuro-chan, gerçek veri).
- Emoji sekmesi: Unicode kategorileri, kategori şeridi, yapışkan başlıklar, favoriler, sık kullanılanlar, ten rengi.
- GIF sekmesi: `GifSource` arayüzü, karolar, staggered grid, favoriler; bugün dürüst boş durum.
- Uzun basınca önizleme, "hareketi azalt" desteği.

**Faz 5: Medya ekleri** ✅ *(2026-12-25: Photo Picker (en fazla 4, izin gerektirmiyor), X tarzı yatay önizleme, kaldırma, ALT açıklama sheet'i (1000 karakter). kurozora-web `PostFeedRequest` ek kabul etmediği için `ComposerCapabilities.images = false`; resim ekliyken gönderim engelleniyor ve nedeni yazıyor (K7). Düzenleme modunda resim eklenemiyor. **Gboard `contentReceiver` eklenmedi:** Compose'da yalnızca `TextFieldState` tabanlı alan içerik alabiliyor, editörümüz Faz 3'te bilerek `TextFieldValue` ile yazıldı; bunun için editörün taşınması ayrı bir iş. Kırpma aracı ve `animateBounds` yerine `animateItem` kullanıldı.)*
- Photo Picker (`PickMultipleVisualMedia`, en fazla 4) ve `contentReceiver` (Gboard).
- Grid önizleme (heron): kaldır, ALT sheet'i, `animateBounds`.
- İsteğe bağlı: mevcut `ProfileImageStudio` kırpma aracını yeniden kullanmak.
- Gönderim engeli ve açıklaması.

**Faz 6: Anket** ✅ *(2026-12-25: Faz 1'deki `PollDraft` üstüne kart: webdeki gibi 2 zorunlu + 2 isteğe bağlı seçenek (25 karakter), büyük/küçük harf duyarsız tekrar uyarısı, 6 süre çipi (varsayılan 1 gün), "Anketi kaldır". Web'de süre açılır menüde; burada çip. API anket kabul etmediği için `ComposerCapabilities.polls = false`: anket varken gönderim engelli ve nedeni yazıyor. Düzenleme modunda anket eklenemiyor. `ComposerCapabilities` `core/feed/` altına taşındı.)*
- Primal'den uyarlanmış anket kartı: 2+2 seçenek, 25 karakter, tekrar kontrolü, süre çipleri, kaldırma.
- Gönderim engeli.

**Faz 7: Etiketler** ✅ *(2026-12-25: `@` kullanıcı, `[[`/`『`/`《` katalog önerileri; liste araç çubuğunun üstünde, klavyenin örtmediği yerde. Webdeki `/feed/mentions/search` mobil API'de olmadığı için `KurozoraMentionSource` uygulamanın aramasını (`KKSearchType`) kullanıyor, kimlikleri `ItemBatchFetcher` ile dolduruyor; türler webdeki gibi sırayla (Anime, Manga, Oyun, Karakter, Kişi, Stüdyo). Webdeki gibi metne başlık değil slug yazılıyor (`[[sousou-no-frieren]] `, `@kirito `), kapanış iki kez yazılmıyor. **Şarkılar yok:** API şarkıya slug vermiyor. `#` için öneri yok (API yok). Ok tuşları, Enter/Tab, Esc ve Geri; elle kapatılan öneri o etiket bitene kadar kapalı kalıyor. Katalog `{type,id}` listesi tutuluyor ama API almadığı için gönderilmiyor; etiketler düz metin gideceğinden bunu söyleyen not çıkıyor, gönderim engellenmiyor (`@` etiketlerini sunucu zaten bağlıyor). Arama 250 ms bekletiliyor (web 100 ms).)*
- İmleç altında öneri listesi (`@` kullanıcı, `[[`/`『`/`《` katalog), klavyeyle gezinme.
- Seçilen öğeyi metne ekleme, `mentions` listesi.
- `#` hashtag: bugün öneri yok (API yok), sadece renklendirme.

**Faz 8: Taslaklar** ✅ *(2026-12-25: Webdeki gibi yer başına tek taslak: yeni gönderi için bir, her yanıtlanan mesaj için bir; alıntılar ayrı tutuluyor, düzenlemelerde taslak yok. Metin, NSFW/spoiler, anket ve katalog etiketleri her değişiklikten 400 ms sonra kaydediliyor; resimler saklanmıyor (Photo Picker izni süreçle bitiyor) ve diyalog bunu söylüyor. Kapatırken "Taslağı kaydet / Vazgeç / Düzenlemeye devam et". Açılan taslak için "Kaydettiğin taslak açıldı · Temizle" (geri al ile döner). Hesap kapsamlı ayar anahtarında JSON (en yeni 20 taslak); çıkış yapınca `clearScopePreferences` siliyor, hesap değişince eski hesabın taslağı yenisine yazılmıyor. **Taslaklar sheet'i yapılmadı:** web tek taslak tutuyor, yeni gönderi için tek taslakla liste anlamsız.)*
- `FeedDraftStore`: hesap başına; yanıtlarda üst mesaja bağlı.
- Otomatik kayıt (400 ms gecikmeyle), çıkış diyaloğu, taslaklar sheet'i (heron).
- Hesap değişince taslak sızmaması.

**Faz 9: Feed'de gösterim (Karar K6)** ✅ *(2026-12-25: Önizlemenin çizicisi `ui/components/messages/FeedMarkdownBody` olarak paylaşıldı; feed kartı (`FeedRichMessageContent`) ve composer önizlemesi aynı çiziciyi kullanıyor. Biçim, dokununca açılan spoiler, satır içi Kuro-chan sticker, listeler, tablolar, kod. Linkler (yalnızca http/https) ve `@kullanıcı` tıklanabilir; kullanıcı `DeepLinkBus.emitUserHandle` ile çözücüden geçip id ile açılıyor (yalnızca rakamdan oluşan ad aramaya gidiyor). Katalog etiketleri renkli metin: API hangi öğeye işaret ettiğini vermiyor. Sunucudaki özel emojiler `:ad:` olarak kalıyor (API `glyphs` haritası vermiyor). Alıntı ve yanıt özetleri `FeedMarkdownPlainText` ile işaretsiz. Link önizleme kartları, GIF/resim ekleri ve çeviri aynen duruyor. Web 125 mesajda biçim yok; bugünkü düz metin mesajlar aynı görünüyor.)*
- `FeedMessageCard` Faz 1 parser'ını kullanacak, böylece sitede yazılmış zengin mesajlar Android'de ham görünmeyecek.
- Spoiler'a dokununca açılıyor, sticker ve emoji satır içi görsel (`InlineTextContent`), GIF galerisi, tablo, yapılacaklar listesi.

**Faz 10: Cila** ✅ *(2026-12-25: Erişilebilirlik taraması: ikon düğmelerinin hepsinde açıklama var (süs ikonları hariç). **Spoiler sızıntısı kapatıldı:** gizli metin saydam çizildiği için TalkBack okuyordu; gizliyken "[Spoiler]" okunuyor ve "Dokunarak göster" eylemi var (tablo hücreleri dahil). Yapılacaklar maddesi durumunu söylüyor. Haptic: emoji/sticker/öneri seçimi ve anket düğmesi hafif, Paylaş onay titreşimi. RTL: composer ve önerilerdeki `@kullanıcı` `isolateLtr` ile. Temalar: composer yalnızca tema token'ları kullanıyor (fotoğraf üstündeki koyu düğme zemini hariç). `proguard-rules.pro` zaten tüm `@Serializable` sınıfları tutuyor, değişiklik gerekmedi. **Denenmeyenler:** tablet düzeni (cihaz yok) ve release/R8 derlemesi (API anahtarı gerekiyor).)*
- Erişilebilirlik: tüm ikon düğmelerine `contentDescription`, panel için TalkBack sırası.
- RTL (`isolateLtr`), haptic geri bildirim, 7 dilde metinler.
- Tablet dialog'u, karanlık/OLED temalar.
- `proguard-rules.pro` güncellemesi (taslaklar için `@Serializable` modeller).

---

## 6. Test planı (saf JVM, AGENTS.md §6.12)

| Konu | Test |
| :--- | :--- |
| Parser | Web örnekleri: iç içe biçim, kaçış karakteri `\*`, satır aşan işaret (yok sayılmalı), tablo hizaları, liste türü değişimi, galeri 1/2/4/5 URL |
| Sayaç | `**ab**` → 2, `:kurochan-heart:` → 1, 👍 → 2, 👨‍👩‍👧 → 8, satır sonları sayılmıyor, taşma başlangıcı |
| Düzenleme | Seçimle/seçimsiz sarma, çok satırda kod → blok, liste aç/kapat, akıllı Enter (madde/numara/boş madde/yapılacaklar) |
| Etiket tetiği | `@ki`, `[[naru`, `『ナル`, `#アニメ`, boşlukta kapanma |
| Anket | <2 seçenek, büyük/küçük harf duyarsız tekrar, `<>` temizleme, 25 karakter |
| ViewModel | Mod geçişleri, gönderim engelleri (`ComposerCapabilities`), limit, düzenle modunda içerik yükleme, hata akışı (`KurozoraKit.mock()`) |
| Taslaklar | Hesap kapsamı, yanıt anahtarı, otomatik kayıt, silme (`InMemoryKeyValueStore`) |
| Katalog | Paketli sticker token'larının web'dekilerle aynı olması (`kurochan-` + id), arama filtreleri |
| i18n | Mevcut parite testleri yeni anahtarları otomatik kapsıyor |

---

## 7. Kararlar (konuşulacak)

| # | Soru | Öneri |
| :--- | :--- | :--- |
| K1 | Composer overlay mı, route mu? | Overlay (§4.4) |
| K2 | Feed'deki gömülü composer kalksın mı? | Evet; yalnızca FAB |
| K3 | Thread modalındaki yanıt çubuğu ne olsun? | Dokununca tam ekran composer (yanıt modunda) |
| K4 | `:token:` editörde nasıl görünsün? | Tint renkli metin + panel/önizlemede görsel (metin alanında satır içi resim mümkün değil) |
| K5 | Önizleme sekmesi olsun mu? | Evet, aynı renderer ile |
| K6 | Feed'de zengin gösterim (Faz 9) bu işin parçası mı? | Evet; yoksa önizleme ile feed farklı görünür |
| K7 | Backend desteklemeyen ekler gönderimi engellesin mi, yoksa sessizce düşsün mü? | Engellesin ve nedenini söylesin (dürüst UX) |
| K8 | NSFW/Spoiler düğmeleri ne olsun? | Web'den kalktı. Spoiler `\|\|…\|\|` biçim düğmesi olsun. NSFW'yi Kirito'ya soralım (API hâlâ `is_nsfw` istiyor) |
| K9 | Yeni composer bir bayrak arkasında mı yayınlansın? | Evet. `FeatureFlags.feedComposerV2`: debug'da açık, release'te Faz 9'a kadar kapalı |
| K10 | Video eki? | Hayır (web'de yok) |
| K11 | Stoat'tan kod kopyalansın mı? | Hayır. AGPL-3.0; yalnızca yöntem referansı. Kopyalamak istenirse önce Kirito onay vermeli |
| K12 | Resim eki: sistem Photo Picker'ı mı, Stoat gibi klavye alanında galeri mi? | Photo Picker (izin gerektirmiyor). Klavye alanında galeri `READ_MEDIA_IMAGES` izni ister ve Play politikası açısından gerekçe gerektirir |
| K13 | Emoji verisi: web'deki 7 kategori/257 emoji mi, tam Unicode seti mi? | Web ile aynı set (feed'de tutarlılık). Tam set için Unicode verisi lisansıyla birlikte ayrı bir JSON eklenir |

## 8. Kirito'ya sorulacaklar (backend)
1. API'de `poll`, `mentions` ve ek (attachment) alanlarının adları ve şekilleri. Anketin `FeedMessage` yanıtında nasıl döndüğü (oylar, kalan süre, kullanıcının oyu) ve oy verme endpoint'i.
2. Sticker ve özel emoji kataloğu için endpoint (token, url, staticUrl, alt, tags).
3. GIF araması, trend ve favoriler için mobil endpoint'ler. Sağlayıcı hangisi ve hangi atıf gerekli?
4. `is_nsfw` ve `is_spoiler` kalıcı mı?
5. Etiket arama endpoint'i mobile açılacak mı, ve `#hashtag` sayfası API'de olacak mı?
6. Karakter sayımı sunucuda da web'deki gibi mi yapılıyor (işaretler hariç)?
7. Yeni bookmark (yer imi) özelliği.
