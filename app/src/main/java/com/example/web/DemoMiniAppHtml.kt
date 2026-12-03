package com.example.web

object DemoMiniAppHtml {
    const val DEMO_HOST = "demo.ekrantahlil.local"

    val HTML: String = """
        <!DOCTYPE html>
        <html lang="uz">
        <head>
            <meta charset="UTF-8" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
            <title>Mini-App Namunasi</title>
            <style>
                * { box-sizing: border-box; margin: 0; padding: 0; }
                body {
                    font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                    background: #0f172a;
                    color: #f8fafc;
                    padding: 18px 16px 64px;
                    line-height: 1.5;
                }
                .topbar {
                    display: flex;
                    align-items: center;
                    justify-content: space-between;
                    padding-bottom: 16px;
                    border-bottom: 1px solid #1e293b;
                    margin-bottom: 18px;
                }
                .brand {
                    font-size: 18px;
                    font-weight: 700;
                    color: #38bdf8;
                }
                .badge {
                    font-size: 12px;
                    background: #1e293b;
                    color: #00d2b8;
                    padding: 5px 11px;
                    border-radius: 999px;
                    border: 1px solid #334155;
                }
                .notice {
                    background: linear-gradient(135deg, #172554, #1e293b);
                    border: 1px solid #3b82f6;
                    border-radius: 16px;
                    padding: 14px 16px;
                    margin-bottom: 18px;
                }
                .notice-title {
                    font-size: 14px;
                    font-weight: 700;
                    color: #93c5fd;
                    margin-bottom: 4px;
                }
                .notice-body {
                    font-size: 13px;
                    color: #e2e8f0;
                }
                .card {
                    background: #1e293b;
                    border: 1px solid #334155;
                    border-radius: 18px;
                    overflow: hidden;
                    margin-bottom: 18px;
                }
                .card-cover {
                    width: 100%;
                    height: 180px;
                    object-fit: cover;
                    display: block;
                    background: #0b1120;
                }
                .card-content {
                    padding: 16px;
                }
                .card-title {
                    font-size: 17px;
                    font-weight: 700;
                    color: #f1f5f9;
                    margin-bottom: 6px;
                }
                .card-desc {
                    font-size: 13.5px;
                    color: #94a3b8;
                    margin-bottom: 14px;
                }
                .row {
                    display: flex;
                    align-items: center;
                    justify-content: space-between;
                }
                .price {
                    font-size: 18px;
                    font-weight: 800;
                    color: #00d2b8;
                }
                .cta {
                    background: #3b82f6;
                    color: white;
                    border: none;
                    padding: 9px 16px;
                    border-radius: 12px;
                    font-weight: 600;
                    font-size: 13px;
                }
                .profile-card {
                    display: flex;
                    align-items: center;
                    gap: 14px;
                    background: #1e293b;
                    border: 1px solid #334155;
                    border-radius: 18px;
                    padding: 14px;
                    margin-bottom: 18px;
                }
                .avatar {
                    width: 60px;
                    height: 60px;
                    border-radius: 50%;
                    object-fit: cover;
                    border: 2px solid #00d2b8;
                }
                .profile-name {
                    font-size: 16px;
                    font-weight: 700;
                    color: #f8fafc;
                }
                .profile-sub {
                    font-size: 13px;
                    color: #94a3b8;
                }
                .empty-hint {
                    text-align: center;
                    font-size: 12px;
                    color: #64748b;
                    padding: 28px 12px;
                }
            </style>
        </head>
        <body>
            <div class="topbar">
                <span class="brand">Mini-App Markazi</span>
                <span class="badge">Jonli namuna</span>
            </div>

            <div class="notice">
                <p class="notice-title">Bildirishnoma xabari</p>
                <p class="notice-body">Istalgan matn yoki rasm ustiga 2 marta bosing: uni oʻzgartiring, yashiring yoki telefoningizdan rasm qoʻying. Boʻsh joyni bossangiz hech nima chiqmaydi.</p>
            </div>

            <div class="profile-card">
                <img class="avatar" alt="Profil rasmi" src="data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='120' height='120' viewBox='0 0 120 120'><rect width='120' height='120' fill='%231d4ed8'/><circle cx='60' cy='46' r='22' fill='%23bae6fd'/><path d='M22 108c6-22 24-32 38-32s32 10 38 32' fill='%23bae6fd'/></svg>" />
                <div>
                    <h3 class="profile-name">Sardorbek Alimov</h3>
                    <p class="profile-sub">Tasdiqlangan foydalanuvchi • Toshkent</p>
                </div>
            </div>

            <div class="card">
                <img class="card-cover" alt="Mahsulot rasmi" src="data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='600' height='320' viewBox='0 0 600 320'><defs><linearGradient id='g' x1='0' y1='0' x2='1' y2='1'><stop offset='0' stop-color='%230ea5e9'/><stop offset='1' stop-color='%236366f1'/></linearGradient></defs><rect width='600' height='320' fill='url(%23g)'/><circle cx='470' cy='90' r='55' fill='rgba(255,255,255,0.18)'/><rect x='48' y='180' width='220' height='24' rx='12' fill='rgba(255,255,255,0.28)'/><rect x='48' y='220' width='140' height='16' rx='8' fill='rgba(255,255,255,0.2)'/></svg>" />
                <div class="card-content">
                    <h2 class="card-title">Smart Soat Pro X</h2>
                    <p class="card-desc">Suv oʻtkazmaydigan AMOLED ekran, 14 kunlik batareya va sport rejimlari bilan.</p>
                    <div class="row">
                        <span class="price">1 250 000 soʻm</span>
                        <button class="cta" type="button">Buyurtma berish</button>
                    </div>
                </div>
            </div>

            <div class="empty-hint">
                ↑ Yuqoridagi matnlar va rasmlarni sinab koʻring (boʻsh joyga 2× bossangiz hech nima chiqmaydi)
            </div>
        </body>
        </html>
    """.trimIndent()
}
