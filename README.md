# Burk AI 1.2

Android için cihazda çalışan kişisel yapay zekâ asistanı. Yazılı sohbeti, Türkçe sesli yanıtı ve fotoğraf/video eki incelemeyi destekler. Mavi bulut sağa sola hareket eder; doğrudan kimlik sorularını uygulama “Burk” olarak yanıtlar.

- Android 8.0 ve üzeri, ARM64.
- Yazılı sohbet için ilk kullanımda Gemma 3 1B IT (yaklaşık 806 MB) indirilir. Daha sonra çıkarım internetsiz çalışır.
- İsteğe bağlı görsel model (yaklaşık 546 MB), fotoğrafı veya videodan seçilen en fazla üç kareyi cihazda inceler. Video sesi işlenmez.
- Diktenin çevrimdışı çalışması telefonun konuşma tanıma servisine, sesli yanıt ise yüklü çevrimdışı Türkçe Android sesine bağlıdır.
- Bu sürüm Canva, Gmail veya web araması içermez. Paket adı com.burk.media.blue, önceki sürümlerin yanında ayrı kurulur.

## Derleme

1. Android SDK 35, NDK r27c ve CMake kurun.
2. [llama.cpp](https://github.com/ggml-org/llama.cpp) deposunu `2da668617612d2df773f966e3b0ee22dc2beef7b` revizyonunda alın. `native/` klasörünü CMake ile yapılandırın: `ENGINE_SOURCE` bu kaynağı göstermeli; Android hedefi 26, ABI `arm64-v8a`, STL `c++_static`.
3. `app/java/` kaynaklarını Android 35 sınıfları ile Java 8 hedefi için derleyin, ardından D8 ile minimum API 26 için DEX oluşturun.
4. AAPT2 ile `app/res/` kaynaklarını `app/AndroidManifest.xml` ile paketleyin. DEX ve yerel `lib/arm64-v8a/libburkengine.so` dosyasını ekleyin, APK'yı hizalayın ve kendi imza anahtarınızla imzalayın.

İmza anahtarları, model dosyaları ve kişisel hesap ayarları bu depoya dahil değildir. Model koşulları ayrı geçerlidir: [Gemma](https://ai.google.dev/gemma/terms), [SmolVLM2 GGUF](https://huggingface.co/ggml-org/SmolVLM2-500M-Video-Instruct-GGUF). llama.cpp için MIT bildirimi `llama.cpp-LICENSE` dosyasındadır.
