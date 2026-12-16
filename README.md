# SnapKeep (Android — Kotlin & Jetpack Compose)

SnapKeep is an offline-first visual notes and product catalog Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, and **Room (SQLite)**.

## Architecture & Key Features

- **Offline-First Source of Truth**: All notes, products, categories, settings, and pending sync operations are written atomically to SQLite (`SnapKeepDatabase`) via `SnapKeepRepository`. No sign-in or internet connection is required.
- **Image Capture & Compression**: Supports camera capture (`TakePicture` + `FileProvider`) and zero-permission Photo Picker (`PickVisualMedia`), EXIF-aware rotation, JPEG compression, and lightweight thumbnail generation stored privately in app storage (`ImageStorageManager`).
- **Sync Engine (`SyncManager`)**: Backend-agnostic sync queue with `AndroidConnectivityMonitor`, single-flight `Mutex` guard (preventing concurrent syncs across network transitions), operation coalescing, conflict protection, and tombstone-first deletions.
  - Because Firebase setup was declined during generation, `LocalOnlyCloudBackend` is wired by default so the app runs cleanly offline/local-only without fabricating cloud syncs. Implement `CloudSyncBackend` to connect a remote backend when ready.
- **Search, Categories & Visual Organization**: Instant local SQLite search across titles, descriptions, and categories; Pinned and All Entries sections; Grid & List views; pastel card tints; Soft Delete (Trash), Restore, and Archive.
- **Backup & Maintenance**: Export and import full JSON backups via Android's Storage Access Framework, inspect image storage usage, clear temporary camera cache without touching the database, and switch between Light, Dark, and System themes.

## Running Tests

```bash
./gradlew :app:testDebugUnitTest
```
