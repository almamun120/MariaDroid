package com.mariadroid.server;

import java.util.HashMap;
import java.util.Map;

/** ভাষা: বাংলা লেখাটিই চাবি; ইংরেজি ও আরবী অনুবাদ নিচের তালিকায়। */
final class L {
    static volatile String lang = "bn";
    private static final Map<String, String[]> TABLE = new HashMap<>();

    static String t(String bn) {
        String[] other = TABLE.get(bn);
        if (other == null || lang.equals("bn")) return bn;
        return other[lang.equals("ar") ? 1 : 0];
    }

    static boolean has(String bn) { return TABLE.containsKey(bn); }

    private static void add(String bn, String en, String ar) { TABLE.put(bn, new String[]{en, ar}); }

    static {
        part0();
        part1();
        part2();
        part3();
        part4();
    }

    private static void part4() {
        add("টেবিল ম্যানেজার",
                "Table manager",
                "مدير الجداول");
        add("+ নতুন টেবিল",
                "+ New table",
                "+ جدول جديد");
        add("কোনো টেবিল নেই",
                "No tables",
                "لا توجد جداول");
        add("টেবিলের নাম",
                "Table name",
                "اسم الجدول");
        add("কলামের নাম",
                "Column name",
                "اسم العمود");
        add("+ আরেকটি কলাম",
                "+ Another column",
                "+ عمود آخر");
        add("ডাটা",
                "Data",
                "البيانات");
        add("গঠন",
                "Structure",
                "البنية");
        add("⋮ আরও",
                "⋮ More",
                "⋮ المزيد");
        add("+ সারি",
                "+ Row",
                "+ صف");
        add("🔍 খুঁজুন",
                "🔍 Search",
                "🔍 بحث");
        add("◀ আগের",
                "◀ Previous",
                "◀ السابق");
        add("পরের ▶",
                "Next ▶",
                "التالي ▶");
        add("সব কলাম",
                "All columns",
                "كل الأعمدة");
        add("যে লেখাটি খুঁজবেন",
                "Text to search for",
                "النص المطلوب البحث عنه");
        add("সারিটি পাওয়া যায়নি",
                "Row not found",
                "لم يتم العثور على الصف");
        add("✎ সম্পাদনা",
                "✎ Edit",
                "✎ تعديل");
        add("এই সারিটি ডিলিট করবেন?",
                "Delete this row?",
                "هل تريد حذف هذا الصف؟");
        add("বাইনারি ডাটা এখানে সম্পাদনা করা যায় না",
                "Binary data cannot be edited here",
                "لا يمكن تعديل البيانات الثنائية هنا");
        add("সেভ করুন",
                "Save",
                "حفظ");
        add("কলাম",
                "Columns",
                "الأعمدة");
        add("+ কলাম যোগ",
                "+ Add column",
                "+ إضافة عمود");
        add("ইনডেক্স",
                "Indexes",
                "الفهارس");
        add("ইনডেক্সটি মুছবেন?",
                "Remove this index?",
                "هل تريد حذف هذا الفهرس؟");
        add("+ ইনডেক্স যোগ",
                "+ Add index",
                "+ إضافة فهرس");
        add("ডিফল্ট মান (খালি = নেই)",
                "Default value (empty = none)",
                "القيمة الافتراضية (فارغ = لا شيء)");
        add("নাম বদলান",
                "Rename",
                "إعادة التسمية");
        add("সংজ্ঞা বদলান",
                "Change definition",
                "تغيير التعريف");
        add("নতুন নাম",
                "New name",
                "الاسم الجديد");
        add("সংজ্ঞা পাওয়া যায়নি",
                "Definition not found",
                "لم يتم العثور على التعريف");
        add("CSV এক্সপোর্ট",
                "Export CSV",
                "تصدير CSV");
        add("CSV ইম্পোর্ট",
                "Import CSV",
                "استيراد CSV");
        add("SQL এক্সপোর্ট",
                "Export SQL",
                "تصدير SQL");
        add("তৈরির SQL দেখুন",
                "Show CREATE SQL",
                "عرض أمر الإنشاء SQL");
        add("সব সারি মুছুন",
                "Delete all rows",
                "حذف كل الصفوف");
        add("টেবিল ডিলিট",
                "Drop table",
                "حذف الجدول");
        add("ভিউতে এই কাজ করা যায় না",
                "Not available for a view",
                "غير متاح للعرض (view)");
        add("সব সারি স্থায়ীভাবে মুছে যাবে। চালিয়ে যাবেন?",
                "All rows will be permanently deleted. Continue?",
                "ستُحذف كل الصفوف نهائياً. هل تريد المتابعة؟");
        add("ফাইলটি খালি",
                "The file is empty",
                "الملف فارغ");
        add("টেবিলে এই কলাম নেই: ",
                "The table has no column: ",
                "لا يوجد في الجدول العمود: ");
        add("কলামের সংখ্যা মেলেনি, সারি: ",
                "Column count mismatch, row: ",
                "عدد الأعمدة غير متطابق، الصف: ");
        add("ইম্পোর্ট হওয়া সারি: ",
                "Rows imported: ",
                "الصفوف المستوردة: ");
        add("সম্পন্ন। প্রভাবিত সারি: ",
                "Done. Rows affected: ",
                "تم. الصفوف المتأثرة: ");
    }

    private static void part0() {
        add("সঠিক .deb ফাইল নয়",
                "Not a valid .deb file",
                "ملف .deb غير صالح");
        add("অজানা কম্প্রেশন: ",
                "Unknown compression: ",
                "ضغط غير معروف: ");
        add("tar হেডার অস্বাভাবিক বড়",
                "tar header is unusually large",
                "ترويسة tar كبيرة بشكل غير طبيعي");
        add("অসম্পূর্ণ tar",
                "Incomplete tar",
                "ملف tar غير مكتمل");
        add("অসম্পূর্ণ আর্কাইভ",
                "Incomplete archive",
                "الأرشيف غير مكتمل");
        add("● চালু আছে",
                "● Running",
                "● يعمل");
        add("○ বন্ধ আছে",
                "○ Stopped",
                "○ متوقف");
        add("  (কাজ চলছে…)",
                "  (working…)",
                "  (جارٍ العمل…)");
        add("সার্ভার",
                "Server",
                "الخادم");
        add("ডাটাবেস",
                "Databases",
                "قواعد البيانات");
        add("ইউজার",
                "Users",
                "المستخدمون");
        add("লগ",
                "Log",
                "السجل");
        add("সেটিংস",
                "Settings",
                "الإعدادات");
        add("পরিচিতি",
                "About",
                "حول");
        add("▶ চালু করুন",
                "▶ Start",
                "▶ تشغيل");
        add("আগে সার্ভার ডাউনলোড করুন",
                "Download the server first",
                "نزّل الخادم أولاً");
        add("■ বন্ধ করুন",
                "■ Stop",
                "■ إيقاف");
        add("⟳ রিস্টার্ট",
                "⟳ Restart",
                "⟳ إعادة التشغيل");
        add("ইনস্টল করা সংস্করণ: ",
                "Installed version: ",
                "الإصدار المثبت: ");
        add("নেই",
                "none",
                "لا يوجد");
        add("আপডেট / পুনরায় ইনস্টল",
                "Update / reinstall",
                "تحديث / إعادة التثبيت");
        add("⬇ সার্ভার ডাউনলোড করুন",
                "⬇ Download server",
                "⬇ تنزيل الخادم");
        add("ইন্টারনেট থেকে MariaDB ডাউনলোড হবে (অনেক MB)। আপডেটের আগে ব্যাকআপ নিন।",
                "MariaDB will be downloaded from the internet (many MB). Back up before updating.",
                "سيتم تنزيل MariaDB من الإنترنت (عدة ميغابايت). خذ نسخة احتياطية قبل التحديث.");
        add("আগে সার্ভার বন্ধ করুন",
                "Stop the server first",
                "أوقف الخادم أولاً");
        add("নতুন সংস্করণ আছে কিনা দেখুন",
                "Check for a new version",
                "التحقق من وجود إصدار جديد");
        add("সর্বশেষ সংস্করণই আছে: ",
                "You have the latest version: ",
                "لديك أحدث إصدار: ");
        add("নতুন সংস্করণ পাওয়া যাচ্ছে: ",
                "New version available: ",
                "يتوفر إصدار جديد: ");
        add("সার্ভার মুছুন (ডাটা থাকবে)",
                "Remove server (data is kept)",
                "إزالة الخادم (تبقى البيانات)");
        add("সার্ভার ফাইল মুছে ফেলবেন?",
                "Remove the server files?",
                "هل تريد حذف ملفات الخادم؟");
        add("মুছে ফেলা হয়েছে",
                "Removed",
                "تم الحذف");
        add("হোস্ট: 127.0.0.1\nপোর্ট: ",
                "Host: 127.0.0.1\nPort: ",
                "المضيف: 127.0.0.1\nالمنفذ: ");
        add("\nইউজার: root\n",
                "\nUser: root\n",
                "\nالمستخدم: root\n");
        add("LAN ঠিকানা: ",
                "LAN address: ",
                "عنوان الشبكة المحلية: ");
        add("\n(অন্য ডিভাইস থেকে ঢুকতে '%' হোস্টের ইউজার বানান)",
                "\n(To connect from another device, create a user with host '%')",
                "\n(للاتصال من جهاز آخر، أنشئ مستخدماً بالمضيف '%')");
        add("শুধু এই ফোন থেকে সংযোগ হবে",
                "Only this phone can connect",
                "يمكن الاتصال من هذا الهاتف فقط");
        add("root পাসওয়ার্ড দেখুন",
                "Show root password",
                "عرض كلمة مرور root");
        add("root পাসওয়ার্ড",
                "root password",
                "كلمة مرور root");
        add("রক্ষণাবেক্ষণ",
                "Maintenance",
                "الصيانة");
        add("টেবিল পরীক্ষা (check)",
                "Check tables",
                "فحص الجداول");
        add("টেবিল মেরামত (repair)",
                "Repair tables",
                "إصلاح الجداول");
        add("অপ্টিমাইজ",
                "Optimize",
                "تحسين");
        add("আপডেটের পর ডাটা আপগ্রেড",
                "Upgrade data after an update",
                "ترقية البيانات بعد التحديث");
        add("চলমান সংযোগ",
                "Active connections",
                "الاتصالات النشطة");
        add("সার্ভার স্ট্যাটাস",
                "Server status",
                "حالة الخادم");
        add("✖ ডাউনলোড বাতিল করুন",
                "✖ Cancel download",
                "✖ إلغاء التنزيل");
        add("প্যাকেজ তালিকা আনা হচ্ছে…",
                "Fetching package list…",
                "جارٍ جلب قائمة الحزم…");
        add("ইনস্টল হচ্ছে: ",
                "Installing: ",
                "جارٍ التثبيت: ");
        add("ডাউনলোড হচ্ছে: ",
                "Downloading: ",
                "جارٍ التنزيل: ");
        add("মোট: ",
                "Total: ",
                "الإجمالي: ");
        add("এই প্যাকেজ: ",
                "This package: ",
                "هذه الحزمة: ");
        add("গতি: ",
                "Speed: ",
                "السرعة: ");
        add("আনুমানিক বাকি সময়: ",
                "Estimated time left: ",
                "الوقت المتبقي تقريباً: ");
        add("সার্ভার ডাউনলোড",
                "Server download",
                "تنزيل الخادم");
        add("ইনস্টল সম্পন্ন",
                "Installation complete",
                "اكتمل التثبيت");
        add("ভাষা",
                "Language",
                "اللغة");
        add("অ্যান্ড্রয়েডে MySQL-সামঞ্জস্যপূর্ণ MariaDB সার্ভার",
                "MySQL-compatible MariaDB server for Android",
                "خادم MariaDB المتوافق مع MySQL لنظام أندرويد");
        add("ডেভেলপার",
                "Developer",
                "المطوّر");
        add("✉ ইমেইল পাঠান",
                "✉ Send email",
                "✉ إرسال بريد إلكتروني");
        add("ইমেইল অ্যাপ পাওয়া যায়নি",
                "No email app found",
                "لا يوجد تطبيق بريد إلكتروني");
        add("ইমেইল কপি করুন",
                "Copy email",
                "نسخ البريد الإلكتروني");
    }

    private static void part1() {
        add("কপি হয়েছে",
                "Copied",
                "تم النسخ");
        add("ব্যবহৃত সফটওয়্যার",
                "Software used",
                "البرامج المستخدمة");
        add("+ নতুন ডাটাবেস",
                "+ New database",
                "+ قاعدة بيانات جديدة");
        add("ডাটাবেসের নাম",
                "Database name",
                "اسم قاعدة البيانات");
        add("তৈরি হয়েছে: ",
                "Created: ",
                "تم الإنشاء: ");
        add("⬆ ইম্পোর্ট (.sql / .sql.gz)",
                "⬆ Import (.sql / .sql.gz)",
                "⬆ استيراد (.sql / .sql.gz)");
        add("কোন ডাটাবেসে? (ফাইলেই ডাটাবেসের নাম থাকলে খালি রাখুন)",
                "Into which database? (leave empty if the file names its own)",
                "إلى أي قاعدة بيانات؟ (اتركه فارغاً إذا كان الملف يحدد الاسم)");
        add("⬇ সব ডাটাবেস এক্সপোর্ট",
                "⬇ Export all databases",
                "⬇ تصدير كل قواعد البيانات");
        add("এখনই ব্যাকআপ নিন",
                "Back up now",
                "نسخ احتياطي الآن");
        add("ব্যাকআপ: ",
                "Backup: ",
                "النسخة الاحتياطية: ");
        add("ব্যাকআপ থেকে রিস্টোর",
                "Restore from backup",
                "الاستعادة من نسخة احتياطية");
        add("ডাটাবেস দেখতে সার্ভার চালু করুন",
                "Start the server to see databases",
                "شغّل الخادم لعرض قواعد البيانات");
        add("টেবিল দেখুন",
                "View tables",
                "عرض الجداول");
        add("এক্সপোর্ট",
                "Export",
                "تصدير");
        add("ইম্পোর্ট",
                "Import",
                "استيراد");
        add("ডিলিট",
                "Delete",
                "حذف");
        add("' স্থায়ীভাবে ডিলিট করবেন?",
                "' — delete permanently?",
                "' — هل تريد الحذف نهائياً؟");
        add("ডিলিট হয়েছে",
                "Deleted",
                "تم الحذف");
        add("কোনো ব্যাকআপ নেই",
                "No backups",
                "لا توجد نسخ احتياطية");
        add("ব্যাকআপ বেছে নিন",
                "Choose a backup",
                "اختر نسخة احتياطية");
        add("বর্তমান টেবিলের উপর লেখা হবে। রিস্টোর করবেন?",
                "Current tables will be overwritten. Restore?",
                "ستتم الكتابة فوق الجداول الحالية. هل تريد الاستعادة؟");
        add("রিস্টোর সম্পন্ন",
                "Restore complete",
                "اكتملت الاستعادة");
        add("+ নতুন ইউজার",
                "+ New user",
                "+ مستخدم جديد");
        add("ইউজার দেখতে সার্ভার চালু করুন",
                "Start the server to see users",
                "شغّل الخادم لعرض المستخدمين");
        add("ইউজার নাম",
                "User name",
                "اسم المستخدم");
        add("পাসওয়ার্ড",
                "Password",
                "كلمة المرور");
        add("হোস্ট (localhost, 127.0.0.1 অথবা %)",
                "Host (localhost, 127.0.0.1 or %)",
                "المضيف (localhost أو 127.0.0.1 أو %)");
        add("কোন ডাটাবেসে পূর্ণ অধিকার (খালি = কোনোটি না)",
                "Database to grant full access (empty = none)",
                "قاعدة البيانات لمنح الصلاحية الكاملة (فارغ = لا شيء)");
        add("নতুন ইউজার",
                "New user",
                "مستخدم جديد");
        add("তৈরি করুন",
                "Create",
                "إنشاء");
        add("নাম, পাসওয়ার্ড ও হোস্ট দিন",
                "Enter name, password and host",
                "أدخل الاسم وكلمة المرور والمضيف");
        add("ইউজার তৈরি হয়েছে",
                "User created",
                "تم إنشاء المستخدم");
        add("বাতিল",
                "Cancel",
                "إلغاء");
        add("অধিকার দেখুন",
                "View privileges",
                "عرض الصلاحيات");
        add("পাসওয়ার্ড বদলান",
                "Change password",
                "تغيير كلمة المرور");
        add("ডাটাবেসে অধিকার দিন",
                "Grant access to a database",
                "منح صلاحية على قاعدة بيانات");
        add("অধিকার",
                "Privileges",
                "الصلاحيات");
        add("সিস্টেম ইউজার। root পাসওয়ার্ড সেটিংস থেকে বদলান।",
                "System user. Change the root password in Settings.",
                "مستخدم النظام. غيّر كلمة مرور root من الإعدادات.");
        add("নতুন পাসওয়ার্ড",
                "New password",
                "كلمة المرور الجديدة");
        add("পাসওয়ার্ড বদলেছে",
                "Password changed",
                "تم تغيير كلمة المرور");
        add("অধিকার দেওয়া হয়েছে",
                "Access granted",
                "تم منح الصلاحية");
        add(" ডিলিট করবেন?",
                " — delete?",
                " — هل تريد الحذف؟");
        add("ডাটাবেস (ঐচ্ছিক)",
                "Database (optional)",
                "قاعدة البيانات (اختياري)");
        add("SQL লিখুন",
                "Write SQL",
                "اكتب أمر SQL");
        add("▶ রান করুন",
                "▶ Run",
                "▶ تنفيذ");
        add("চলছে…",
                "Running…",
                "جارٍ التنفيذ…");
        add("\n… (বাকি অংশ কাটা হয়েছে)",
                "\n… (output truncated)",
                "\n… (تم اختصار الناتج)");
        add("সম্পন্ন (কোনো ফলাফল নেই)",
                "Done (no result)",
                "تم (لا توجد نتائج)");
        add("রিফ্রেশ",
                "Refresh",
                "تحديث");
        add("লগ কপি করুন",
                "Copy log",
                "نسخ السجل");
        add("লগ পরিষ্কার করুন",
                "Clear log",
                "مسح السجل");
        add("লগ খালি",
                "Log is empty",
                "السجل فارغ");
        add("📝 my.cnf সম্পাদনা (সব অপশন)",
                "📝 Edit my.cnf (all options)",
                "📝 تعديل my.cnf (كل الخيارات)");
        add("পোর্ট (1024–65535)",
                "Port (1024–65535)",
                "المنفذ (1024–65535)");
        add("সর্বোচ্চ সংযোগ",
                "Maximum connections",
                "الحد الأقصى للاتصالات");
        add("InnoDB বাফার (MB)",
                "InnoDB buffer (MB)",
                "ذاكرة InnoDB المؤقتة (MB)");
        add("অটো ব্যাকআপ: কত ঘণ্টা পরপর (0 = বন্ধ)",
                "Auto backup every N hours (0 = off)",
                "النسخ التلقائي كل كم ساعة (0 = متوقف)");
        add("কয়টি ব্যাকআপ রাখা হবে",
                "Number of backups to keep",
                "عدد النسخ الاحتياطية المحفوظة");
        add("ব্যাকআপ ফোল্ডার",
                "Backup folder",
                "مجلد النسخ الاحتياطية");
        add("অতিরিক্ত অপশন (প্রতি লাইনে একটি, যেমন --general-log=1)",
                "Extra options (one per line, e.g. --general-log=1)",
                "خيارات إضافية (خيار في كل سطر، مثل --general-log=1)");
    }

    private static void part2() {
        add("ডাউনলোড মিরর",
                "Download mirror",
                "مرآة التنزيل");
        add("LAN/WiFi থেকে সংযোগ অনুমতি",
                "Allow connections from LAN/WiFi",
                "السماح بالاتصال عبر الشبكة المحلية / WiFi");
        add("ফোন চালু হলে সার্ভার চালু",
                "Start server when the phone boots",
                "تشغيل الخادم عند إقلاع الهاتف");
        add("অ্যাপ খুললে সার্ভার চালু",
                "Start server when the app opens",
                "تشغيل الخادم عند فتح التطبيق");
        add("স্ক্রিন বন্ধেও সচল রাখুন (wake lock)",
                "Keep running with screen off (wake lock)",
                "الاستمرار عند إطفاء الشاشة (wake lock)");
        add("💾 সেটিংস সেভ করুন",
                "💾 Save settings",
                "💾 حفظ الإعدادات");
        add("পোর্ট 1024–65535 এর মধ্যে দিন",
                "Port must be between 1024 and 65535",
                "يجب أن يكون المنفذ بين 1024 و65535");
        add("সেভ হয়েছে। চালু থাকলে রিস্টার্ট করুন।",
                "Saved. Restart the server if it is running.",
                "تم الحفظ. أعد تشغيل الخادم إن كان يعمل.");
        add("root পাসওয়ার্ড বদলান",
                "Change root password",
                "تغيير كلمة مرور root");
        add("নতুন root পাসওয়ার্ড",
                "New root password",
                "كلمة مرور root الجديدة");
        add("রিস্টার্ট করলে কার্যকর হবে",
                "Takes effect after restart",
                "يسري بعد إعادة التشغيل");
        add("ডাটা ফোল্ডার",
                "Data folder",
                "مجلد البيانات");
        add("স্টোরেজ পারমিশন দিন",
                "Grant storage permission",
                "منح إذن التخزين");
        add("ফোল্ডার ব্রাউজ করুন",
                "Browse folders",
                "استعراض المجلدات");
        add("আগে স্টোরেজ পারমিশন দিন",
                "Grant storage permission first",
                "امنح إذن التخزين أولاً");
        add("পাথ লিখে সেট করুন",
                "Set by typing a path",
                "التعيين بكتابة المسار");
        add("পূর্ণ পাথ",
                "Full path",
                "المسار الكامل");
        add("ডিফল্ট (অ্যাপের ভেতরে) ফোল্ডার",
                "Default folder (inside the app)",
                "المجلد الافتراضي (داخل التطبيق)");
        add("ব্যাটারি অপ্টিমাইজেশন সেটিংস",
                "Battery optimization settings",
                "إعدادات تحسين البطارية");
        add("← সেটিংসে ফিরুন",
                "← Back to Settings",
                "← العودة إلى الإعدادات");
        add("ত্রুটি",
                "Error",
                "خطأ");
        add("💾 যাচাই করে সেভ করুন",
                "💾 Check and save",
                "💾 فحص وحفظ");
        add("সেভ হয়েছে। রিস্টার্ট করলে কার্যকর হবে।",
                "Saved. Takes effect after restart.",
                "تم الحفظ. يسري بعد إعادة التشغيل.");
        add("যাচাই ছাড়া সেভ হয়েছে (সার্ভার এখনো ইনস্টল হয়নি)",
                "Saved without checking (server not installed yet)",
                "تم الحفظ دون فحص (الخادم غير مثبت بعد)");
        add("ডিফল্ট টেমপ্লেট বসান",
                "Insert default template",
                "إدراج القالب الافتراضي");
        add("বর্তমান লেখা বদলে টেমপ্লেট বসবে (সেভ না করা পর্যন্ত কার্যকর নয়)।",
                "The current text will be replaced by the template (not applied until saved).",
                "سيُستبدل النص الحالي بالقالب (لا يسري حتى تحفظه).");
        add("⬆ উপরে যান",
                "⬆ Up",
                "⬆ للأعلى");
        add("এটি নিন",
                "Use this folder",
                "استخدام هذا المجلد");
        add("নতুন ফোল্ডার",
                "New folder",
                "مجلد جديد");
        add("ফোল্ডারের নাম",
                "Folder name",
                "اسم المجلد");
        add("তৈরি করা যায়নি",
                "Could not create",
                "تعذّر الإنشاء");
        add("\n\nবাইরের স্টোরেজে ডাটা রাখলে ধীর হতে পারে এবং অন্য অ্যাপ ফাইল দেখতে পারবে।",
                "\n\nData on shared storage can be slower, and other apps can see the files.",
                "\n\nقد تكون البيانات على التخزين المشترك أبطأ، ويمكن للتطبيقات الأخرى رؤية الملفات.");
        add("ডাটা কপি করে",
                "Copy data and use",
                "نسخ البيانات ثم الاستخدام");
        add("শুধু সেট করুন",
                "Just use it",
                "التعيين فقط");
        add("ডাটা ফোল্ডার: ",
                "Data folder: ",
                "مجلد البيانات: ");
        add("কোনো ডাটাবেস নেই",
                "No databases",
                "لا توجد قواعد بيانات");
        add("এক্সপোর্ট সম্পন্ন",
                "Export complete",
                "اكتمل التصدير");
        add("ইম্পোর্ট সম্পন্ন",
                "Import complete",
                "اكتمل الاستيراد");
        add("কাজ চলছে…",
                "Working…",
                "جارٍ العمل…");
        add("কোনো ফলাফল নেই",
                "No result",
                "لا توجد نتائج");
        add("ঠিক আছে",
                "OK",
                "موافق");
        add("হ্যাঁ",
                "Yes",
                "نعم");
        add("না",
                "No",
                "لا");
        add("খালি রাখা যাবে না",
                "Cannot be empty",
                "لا يمكن تركه فارغاً");
        add("এখানে যেকোনো MariaDB সার্ভার অপশন লিখতে পারেন।",
                "You can write any MariaDB server option here.",
                "يمكنك كتابة أي خيار من خيارات خادم MariaDB هنا.");
        add("লাইনের শুরুর # তুলে দিলে অপশনটি কার্যকর হবে।",
                "Remove the leading # to enable an option.",
                "احذف علامة # من بداية السطر لتفعيل الخيار.");
        add("এই ফাইলে যা লেখা থাকবে তা সেটিংস পেজের একই মানের চেয়ে অগ্রাধিকার পাবে।",
                "Values in this file override the same values on the Settings page.",
                "القيم في هذا الملف لها الأولوية على القيم نفسها في صفحة الإعدادات.");
        add("datadir, basedir, socket, pid-file, tmpdir অ্যাপ নিজে ঠিক করে।",
                "The app sets datadir, basedir, socket, pid-file and tmpdir itself.",
                "يحدد التطبيق datadir وbasedir وsocket وpid-file وtmpdir بنفسه.");
        add("সংযোগ",
                "Connections",
                "الاتصالات");
        add("অক্ষর ও ভাষা",
                "Character set and time zone",
                "الترميز والمنطقة الزمنية");
        add("মেমরি",
                "Memory",
                "الذاكرة");
        add("InnoDB সেটিংস",
                "InnoDB settings",
                "إعدادات InnoDB");
        add("অন্যান্য",
                "Other",
                "أخرى");
        add("প্যাকেজ পাওয়া যায়নি: ",
                "Package not found: ",
                "الحزمة غير موجودة: ");
        add("যাচাই করতে আগে সার্ভার ডাউনলোড করুন",
                "Download the server before checking",
                "نزّل الخادم قبل الفحص");
        add("my.cnf-এ কোনো ত্রুটি পাওয়া যায়নি",
                "No errors found in my.cnf",
                "لا توجد أخطاء في my.cnf");
        add("my.cnf-এ ভুল আছে:\n",
                "my.cnf has errors:\n",
                "توجد أخطاء في my.cnf:\n");
        add("এই ডিভাইসের CPU সাপোর্টেড নয়",
                "This device's CPU is not supported",
                "معالج هذا الجهاز غير مدعوم");
        add("রিপোজিটরিতে mariadb নেই",
                "mariadb is not in the repository",
                "حزمة mariadb غير موجودة في المستودع");
        add("ডাউনলোড ",
                "Downloading ",
                "جارٍ تنزيل ");
    }

    private static void part3() {
        add("চেকসাম মেলেনি: ",
                "Checksum mismatch: ",
                "عدم تطابق المجموع التدقيقي: ");
        add("ইনস্টল ",
                "Installing ",
                "جارٍ تثبيت ");
        add("mariadbd পাওয়া যায়নি",
                "mariadbd not found",
                "لم يتم العثور على mariadbd");
        add("পুরোনো সার্ভার সরানো যায়নি",
                "Could not move the old server",
                "تعذّر نقل الخادم القديم");
        add("নতুন সার্ভার বসানো যায়নি",
                "Could not put the new server in place",
                "تعذّر وضع الخادم الجديد");
        add("সার্ভার ইনস্টল সম্পন্ন",
                "Server installation complete",
                "اكتمل تثبيت الخادم");
        add("ডাউনলোড বাতিল হয়েছে",
                "Download cancelled",
                "تم إلغاء التنزيل");
        add("অনিরাপদ পাথ: ",
                "Unsafe path: ",
                "مسار غير آمن: ");
        add("ডাটা ফোল্ডার তৈরি করা যায়নি: ",
                "Could not create data folder: ",
                "تعذّر إنشاء مجلد البيانات: ");
        add("ডাটা ফোল্ডার পড়া যাচ্ছে না (স্টোরেজ পারমিশন দিন): ",
                "Cannot read data folder (grant storage permission): ",
                "تعذّرت قراءة مجلد البيانات (امنح إذن التخزين): ");
        add("ফোল্ডারটি খালি নয় এবং এতে ডাটাবেসও নেই। খালি ফোল্ডার বেছে নিন: ",
                "The folder is not empty and has no database. Choose an empty folder: ",
                "المجلد غير فارغ ولا يحتوي على قاعدة بيانات. اختر مجلداً فارغاً: ");
        add("নতুন ডাটাবেস তৈরি হচ্ছে…",
                "Creating a new database…",
                "جارٍ إنشاء قاعدة بيانات جديدة…");
        add("ডাটাবেস তৈরি ব্যর্থ:\n",
                "Database creation failed:\n",
                "فشل إنشاء قاعدة البيانات:\n");
        add("ফাইল নেই: ",
                "Missing file: ",
                "ملف مفقود: ");
        add("সার্ভার চালু হচ্ছে…",
                "Starting server…",
                "جارٍ تشغيل الخادم…");
        add("সার্ভার বন্ধ হয়ে গেছে:\n",
                "The server stopped:\n",
                "توقف الخادم:\n");
        add("সার্ভার চালু আছে, পোর্ট ",
                "Server running on port ",
                "الخادم يعمل على المنفذ ");
        add("সার্ভার সাড়া দিচ্ছে না। লগ দেখুন।",
                "The server is not responding. Check the log.",
                "الخادم لا يستجيب. راجع السجل.");
        add("সার্ভার বন্ধ হচ্ছে…",
                "Stopping server…",
                "جارٍ إيقاف الخادم…");
        add("সার্ভার বন্ধ হয়নি",
                "The server did not stop",
                "لم يتوقف الخادم");
        add("সার্ভার বন্ধ হয়েছে",
                "Server stopped",
                "تم إيقاف الخادم");
        add("এক্সপোর্ট করার মতো ডাটাবেস নেই",
                "No databases to export",
                "لا توجد قواعد بيانات للتصدير");
        add("পূর্ণ পাথ দিন, যেমন /storage/emulated/0/MariaDB",
                "Enter a full path, e.g. /storage/emulated/0/MariaDB",
                "أدخل مساراً كاملاً، مثل /storage/emulated/0/MariaDB");
        add("ফোল্ডার তৈরি করা যায়নি। স্টোরেজ পারমিশন আছে কিনা দেখুন।",
                "Could not create the folder. Check storage permission.",
                "تعذّر إنشاء المجلد. تحقق من إذن التخزين.");
        add("ফোল্ডারে লেখার অনুমতি নেই",
                "No permission to write to the folder",
                "لا يوجد إذن للكتابة في المجلد");
        add("ডাটা কপি করতে হলে ফোল্ডারটি খালি হতে হবে",
                "The folder must be empty to copy data",
                "يجب أن يكون المجلد فارغاً لنسخ البيانات");
        add("বর্তমান ডাটা ফোল্ডারের ভেতরে রাখা যাবে না",
                "It cannot be inside the current data folder",
                "لا يمكن أن يكون داخل مجلد البيانات الحالي");
        add("পাসওয়ার্ড রিসেট করা যায়নি",
                "Could not reset the password",
                "تعذّرت إعادة تعيين كلمة المرور");
        add("নেটওয়ার্ক নেই",
                "No network",
                "لا توجد شبكة");
        add("তৈরি করা যায়নি: ",
                "Could not create: ",
                "تعذّر الإنشاء: ");
        add("পড়া যায়নি: ",
                "Could not read: ",
                "تعذّرت القراءة: ");
        add("সার্ভার অপ্রত্যাশিতভাবে বন্ধ হয়েছে, লগ দেখুন",
                "The server stopped unexpectedly, check the log",
                "توقف الخادم بشكل غير متوقع، راجع السجل");
        add("অটো ব্যাকআপ ব্যর্থ: ",
                "Auto backup failed: ",
                "فشل النسخ الاحتياطي التلقائي: ");
        add("MariaDB সার্ভার",
                "MariaDB server",
                "خادم MariaDB");
        add("চালু আছে — পোর্ট ",
                "Running — port ",
                "يعمل — المنفذ ");
        add("ত্রুটি: ",
                "Error: ",
                "خطأ: ");
        add("বন্ধ করুন",
                "Stop",
                "إيقاف");
    }
}
