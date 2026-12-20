# Burk AI 1.5

Android için cihazda çalışan kişisel yapay zekâ asistanı. Yazılı sohbeti, Türkçe sesli yanıtı ve fotoğraf/video eki incelemeyi destekler. Mavi bulut sağa sola hareket eder; doğrudan kimlik sorularını uygulama “Burk” olarak yanıtlar.

- Android 8.0 ve üzeri, ARM64.
- Yazılı sohbet için ilk kullanımda Gemma 3 1B IT (yaklaşık 806 MB) indirilir. Daha sonra çıkarım internetsiz çalışır.
- İsteğe bağlı görsel model (yaklaşık 546 MB), fotoğrafı veya videodan seçilen en fazla üç kareyi cihazda inceler. Video sesi işlenmez.
- Diktenin çevrimdışı çalışması telefonun konuşma tanıma servisine, sesli yanıt ise yüklü çevrimdışı Türkçe Android sesine bağlıdır.
- Canva ve Gmail bağlı değildir. Paket adı com.burk.media.blue; aynı imzalı Burk AI 1.2, 1.3 veya 1.4’ün üzerine güncellenir.

## Web araştırması
- Bir konu yaz ve **Webde araştır** düğmesine dokun. “İnternetten ... bul” ve “... araştır” gibi açık komutlar da araştırma ekranına gider. Normal sohbet çevrimdışı kalır.
- Anahtar yokken Crossref akademik dizini aranır; bu tüm webi taramaz. **Ayarlar → Web araştırması** bölümünden kendi [Tavily](https://app.tavily.com/) anahtarını ekleyince genel web araması açılır. Tavily araması bir gelişmiş ve, mümkünse, bir tamamlayıcı sorgu çalıştırır.
- Arama sorgusu sağlayıcıya iletilir; geçmiş ve ekler gönderilmez. Sonuçlar yerelde ayıklanır. Başlıklar ve kısa kaynak alıntıları bağlantılarıyla verilir; kesin bilgi veya yerel model özeti olarak sunulmaz. Belirli bir isim için tırnak, il veya ilçe eklemek aramayı daraltır.
- Anahtar telefonun Android Keystore anahtarıyla şifrelenerek saklanır. Kaynakta ve APK’da hazır API anahtarı yoktur.

## YouTube
- “YouTube’u aç”, “YouTube’da Barış Manço Gülpembe çal” veya “YouTube’da Evrenin Ötesi kanalını bul” yazabilir veya dikteyle girip gönderebilirsin. Bir ad yazıp **YouTube** düğmesine de dokunabilirsin.
- YouTube bağlantıları ve @kullanıcıadları doğrudan açılır. Uygulama önce resmi YouTube uygulamasını, yoksa tarayıcıyı açmayı dener.
- Tavily anahtarı ve web araması izni varsa, Burk yalnızca net bir eşleşme bulduğunda video ya da kanal bağlantısını açar. Anahtar yoksa veya eşleşme belirsizse YouTube’un kendi arama sonuçları açılır. Rastgele video veya kanal seçilmez.
- Web araştırması ve normal çevrimdışı sohbet korunur. Gemini görsel üretimi dahil değildir.

## Görsel üretimi
- **Ayarlar → Görsel üretimi** bölümünde bir kez Cloudflare Workers Free Account ID ve Workers AI API anahtarı gir. Anahtarını sohbete veya kaynak koduna koyma.
- Bir tarif yazıp **Görsel üret** düğmesine dokun veya “Görsel üret: sisli bir İstanbul sokağı” komutu ver. Yalnızca tarif Cloudflare’a gönderilir. Oluşan görseli sohbette görür ve dosyaya kaydedebilirsin. Bu, yalnızca metinden görsel üretimidir; referans görsel düzenleme değildir.
- Model [FLUX.1 Schnell](https://developers.cloudflare.com/workers-ai/models/flux-1-schnell/) ve bağlantı belgelenmiş Workers AI REST API’sidir; MCP veya Gemini kullanılmaz. Telefonun internete bağlı olmalıdır. Ücretli plana otomatik geçiş yoktur. Ücret riskini önlemek için Workers Free hesap kullan.
- Hesap bilgileri Android Keystore ile korunur ve ayarlardan cihazdan silinebilir. APK içinde hazır anahtar bulunmaz.

## Derleme

1. Android SDK 35, NDK r27c ve CMake kurun.
2. [llama.cpp](https://github.com/ggml-org/llama.cpp) deposunu `2da668617612d2df773f966e3b0ee22dc2beef7b` revizyonunda alın. `native/` klasörünü CMake ile yapılandırın: `ENGINE_SOURCE` bu kaynağı göstermeli; Android hedefi 26, ABI `arm64-v8a`, STL `c++_static`.
3. `app/java/` kaynaklarını Android 35 sınıfları ile Java 8 hedefi için derleyin, ardından D8 ile minimum API 26 için DEX oluşturun.
4. AAPT2 ile `app/res/` kaynaklarını `app/AndroidManifest.xml` ile paketleyin. DEX ve yerel `lib/arm64-v8a/libburkengine.so` dosyasını ekleyin, APK'yı hizalayın ve kendi imza anahtarınızla imzalayın.

İmza anahtarları, model dosyaları ve kişisel hesap ayarları bu depoya dahil değildir. Model koşulları ayrı geçerlidir: [Gemma](https://ai.google.dev/gemma/terms), [SmolVLM2 GGUF](https://huggingface.co/ggml-org/SmolVLM2-500M-Video-Instruct-GGUF). llama.cpp için MIT bildirimi `llama.cpp-LICENSE` dosyasındadır.
