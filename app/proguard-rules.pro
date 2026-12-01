# Room, WorkManager and Compose ship their own consumer rules.
# libphonenumber-android loads its metadata from assets; nothing extra is needed.
-keep class app.ubdialer.telecom.UbInCallService { *; }
-keep class app.ubdialer.telecom.UbCallScreeningService { *; }
-keep class app.ubdialer.data.update.UpdateWorker { *; }
