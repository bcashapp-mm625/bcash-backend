# B Cash API - النشر على Neon + Render (مجاني)

## 1) قاعدة البيانات: Neon (PostgreSQL مجاني)
1. افتح neon.tech واعمل حساب مجاني (بريدك، من غير كارت).
2. Create project -> اسمه bcash -> اختار أقرب region.
3. من Dashboard انسخ Connection string (Pooled connection) - شكله:
   postgresql://user:pass@ep-xxx-pooler.eu-central-1.aws.neon.tech/neondb?sslmode=require
4. افتح SQL Editor في Neon والصق محتوى schema.sql وشغّله.

## 2) السيرفر: Render (مجاني)
1. ارفع مجلد bcash-backend على GitHub (repo خاص).
2. render.com -> New -> Web Service -> اختار الـrepo.
3. Runtime: Node. Build: npm install. Start: node server.js.
4. Environment variables:
   - DATABASE_URL = رابط Neon
   - PGSSL = on
   - JWT_SECRET = نص عشوائي 40 حرف (openssl rand -hex 32)
   - ADMIN_EMAIL = بريد الأدمن
   - ADMIN_PASSWORD = كلمة مرور قوية (6 أحرف على الأقل)
5. Deploy -> هياخد الرابط زي https://bcash-api.onrender.com
6. جرّب: https://bcash-api.onrender.com/health -> لازم يرجع {"ok":true}

## 3) ربط التطبيق
- افتح التطبيق -> "إعدادات السيرفر" -> الصق رابط Render -> سجّل حساب أو ادخل.
- تطبيق الأدمن: نفس الرابط + بريد/كلمة مرور الأدمن اللي في ADMIN_EMAIL/ADMIN_PASSWORD.

## حدود الخطة المجانية (بصراحة)
- Neon مجاني: 0.5 GB تخزين - يكفي لمئات الآلاف من سجلات الإجماليات، مش لملايين العمليات النصية.
- Render مجاني: السيرفر بينام بعد 15 دقيقة بدون استخدام، وأول طلب بعده بياخد 30-50 ثانية.
- 500 ألف مستخدم فعليين محتاجين خطة مدفوعة (Neon ~19 دولار/شهر + Render ~7 دولار/شهر). المجاني كويس للتجربة وأول آلاف المستخدمين.

## الأمان
- كلمات المرور bcrypt، والجلسات JWT صالحة 90 يوم.
- rate limit على الدخول والتسجيل (20 طلب/دقيقة).
- الأدمن بس يقدر يشوف المستخدمين ويوقفهم.

