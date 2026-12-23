# TudyFriends

Oyuncu kafalı GUI menüsü, arkadaş istatistikleri, giriş/çıkış bildirimleri ve asenkron SQLite depolamaya sahip modern arkadaşlık eklentisi.

## Öne Çıkan Özellikler

- 54 slotluk oyuncu kafalı arkadaşlar menüsü, çevrimiçi durumu ve son görülme bilgisi
- Sohbette tıklanabilir `[Kabul Et]` / `[Reddet]` butonlarıyla arkadaşlık isteği sistemi
- Arkadaş istatistik menüsü (oynama süresi, öldürme, ölüm, kırılan blok) ve silme onay menüsü
- Oyuncu bazlı arkadaşlık isteği ve arkadaş giriş/çıkış bildirimi ayarları
- TudyTpa ve TudySettings için `Sadece Arkadaşlar` erişim kontrolü API'si

## Komutlar

| Komut | Türkçe Alias | Açıklama |
| :--- | :--- | :--- |
| `/friend` | `/friends, /arkadas, /arkadaslar` | Arkadaşlar GUI menüsünü açar |
| `/friend add <oyuncu>` | `/arkadas ekle <oyuncu>` | Oyuncuya arkadaşlık isteği gönderir |
| `/friend accept <oyuncu>` | `/arkadas kabul <oyuncu>` | Gelen arkadaşlık isteğini kabul eder |
| `/friend deny <oyuncu>` | `/arkadas reddet <oyuncu>` | Gelen arkadaşlık isteğini reddeder |
| `/friend del <oyuncu>` | `/arkadas sil <oyuncu>` | Oyuncuyu arkadaşlıktan çıkarır |
| `/tudyfriends reload` | `—` | Yapılandırma ve mesaj dosyalarını yeniler |

## Yetkiler (Permissions)

| Yetki | Varsayılan | Açıklama |
| :--- | :---: | :--- |
| `tudyfriends.admin` | `op` | Eklenti yapılandırmasını yenileme yetkisi |

## Kurulum

### Gereksinimler
- Paper 26.4.1+ & Java 25

### Adımlar
1. En güncel `TudyFriends-1.0.jar` dosyasını [Releases](https://github.com/TudyProjects/TudyFriends/releases/latest) sayfasından indirin.
2. İndirdiğiniz `.jar` dosyasını sunucunuzun `plugins/` klasörüne atın.
3. Sunucuyu başlatın; `plugins/TudyFriends/` altında yapılandırma ve veri dosyaları otomatik oluşturulur.
4. `config.yml` üzerinden ayarları ve isteğe bağlı `auto-update: true` otomatik güncelleme seçeneğini düzenleyin.

---
**Geliştirici:** `tudy314` · **Seri:** [TudyProjects](https://github.com/TudyProjects)
