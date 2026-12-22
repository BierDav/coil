# Coil on the CLR (DotKt): notes

Branch `clr/dotkt` of BierDav/coil builds Coil 3.7.0 for .NET with DotKt (SDK `DotKt.Sdk.Mpp` 0.9.41),
following tmyt/dotktx.compose: upstream common sources unchanged, CLR actuals beside them, assembly
names `DotKtX.<root package in PascalCase>`. Everything lives in `clr/`; CI is
`.github/workflows/clr.yml`, and packages go to the rolling prerelease `ci-clr-dotkt`.

## Layout

| Project | Upstream | Assembly / package | Built in CI |
|---|---|---|---|
| `clr/Okio` | square/okio `parent-3.18.2`, module `okio` | `DotKtX.Okio` | yes |
| `clr/CoilCore` | `coil-core` | `DotKtX.Coil3` | yes |
| `clr/CoilNetworkCore` | `coil-network-core` | `DotKtX.Coil3.Network` | yes |
| `clr/Coil` | `coil` (singleton loader) | `DotKtX.Coil3.Singleton` | yes |
| `clr/CoilComposeCore` | `coil-compose-core` | `DotKtX.Coil3.Compose.Core` | needs Compose UI/foundation on the CLR |
| `clr/CoilCompose` | `coil-compose` | `DotKtX.Coil3.Compose` | needs Compose UI/foundation on the CLR |
| `clr/CoilNetworkKtor3` | `coil-network-ktor3` | `DotKtX.Coil3.Network.Ktor3` | needs ktor-client-core + kotlinx-io-okio on the CLR |
| `clr/SkikoApiStub` | (placeholder) | `DotKtX.JetBrains.Skiko` 0.0.0-stub | compile-only |

`coil`, `coil-compose-core` and `coil-compose` share the root package `coil3` / `coil3.compose` with
another module, so their names add the Maven artifact's suffix.

The coil projects compile the upstream source sets **in place** (`$(CoilRoot)coil-core/src/...`), so
there is no copy to drift. Okio is not in this repository, so its `commonMain` and
`systemFileSystemMain` are vendored unchanged in `clr/Okio/commonMain`.

## Source-set mapping

DotKt compiles a flat common/platform split (`-Xcommon-sources`, no `-Xfragments` graph), so the
CLR fragment is the union of the intermediate source sets a Linux/Native target sees:

- coil-core: `commonMain` (common) + `nonAndroidMain`, `nonJvmCommonMain`, `nonJsCommonMain`,
  `nonAppleMain` (platform, unchanged) + `clrMain`:
  - `WeakReference` over `System.WeakReference` (Native used `kotlin.native.ref.WeakReference`);
  - `totalAvailableMemoryBytes()` = 512 MB, as on Linux/Native;
  - `SkiaImageDecoder.clr.kt`: upstream `nonAndroidMain/.../SkiaImageDecoder.kt` declares an
    intermediate `expect fun decodeBitmap` (actual in `nativeMain`). An `expect` inside the platform
    fragment cannot be matched in a flat split, so the CLR copy folds the Native actual (synchronous
    decode) into the file and the upstream file is excluded from the glob.
- coil-network-core: `commonMain` + `nonAndroidMain` (always ONLINE, no main-thread assertion).
- coil-network-ktor3: `commonMain` + `nonJvmCommonMain`. `nativeMain` only holds an
  `@EagerInitialization` service-loader hook (Kotlin/Native only), so register
  `KtorNetworkFetcherFactory()` in the `ImageLoader` components explicitly.

## Okio: decision

Coil's API exposes Okio (`FileSystem`, `Path`, `BufferedSource`, `ByteString`) in `commonMain`, so
replacing it is not an option without changing upstream sources. There is no Okio CLR port, and
Okio's `commonMain` declares `expect` classes whose non-JVM actuals are pure Kotlin. So
`clr/Okio` is a **full port of the `okio` module minus zlib**:

- common: `commonMain` + `systemFileSystemMain` (unchanged);
- CLR: copies of `nonJvmMain`, `nonJsMain`, `nonAppleMain` (`*.nonApple.kt`), `hashFunctions`, and
  `nativeMain/FileSystem.kt` (`FileSystem.native.kt`), with two edits:
  - `NonJvmPlatform.kt`: `PLATFORM_DIRECTORY_SEPARATOR` was an intermediate `expect`; now a plain
    `val` from `System.OperatingSystem.IsWindows()`;
  - `FileSystem.native.kt`: `SYSTEM = ClrFileSystem`, `SYSTEM_TEMPORARY_DIRECTORY =
    System.IO.Path.GetTempPath()`;
- `ClrFileSystem.kt` (new) replaces `PosixFileSystem` with `System.IO.File`/`Directory`/`FileStream`.
  A `ByteArray` is an `sbyte[]`; `asUByteArray()` views the same storage as the `byte[]` that streams take. A
  stream opened on a `FileHandle` does not close it, so `source`, `sink` and `appendingSink` close the handle right
  away and Okio releases the file with the stream. Without that, writes stay in the `FileStream` buffer.
- Not ported: zlib (`GzipSource`, `ZipFileSystem`, `Inflater`/`Deflater`): Coil does not use it.
- Okio's non-JVM `Lock` is a no-op and `SegmentPool` does not pool, as on Kotlin/Native.

## Skia

Coil's non-Android image type is `org.jetbrains.skia.Bitmap`. The real binding is
`DotKtX.JetBrains.Skiko` (workstream skiko-kotlin on BierDav/dotktx.compose, branch
`clr/compose-ui`). Until it exists, `clr/SkikoApiStub` provides the exact subset of skiko's API that
Coil uses, with throwing bodies, so the Coil code compiles. Build against the real port with
`-p:DotKtXSkikoProject=<path>/Skiko.ktproj` (or swap the `ProjectReference` for a
`PackageReference` once it is published). **Packages from `ci-clr-dotkt` built against the stub do
not decode images.**

## Disk cache on a TV

`nonJsCommonMain/coil3/disk/utils.kt` (unchanged) puts the singleton disk cache at
`FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "coil3_disk_cache"`, which on the CLR is
`Path.GetTempPath()`, i.e. `$TMPDIR` or `/tmp`. On a Tizen TV the app may only write to its own
directories, so the host should either

- set `TMPDIR` to the app's data directory (`Tizen.Applications.Application.Current.DirectoryInfo.Data`)
  before the first image load, or (preferred)
- pass `diskCache { DiskCache.Builder().directory(appData.toPath() / "coil3_disk_cache").build() }`
  to its `ImageLoader`.

## Runtime status

`clr/tests/CoilSmoke` passes in CI. It covers Okio buffers, hashes and files, `DiskCache`, `MemoryCache`, and the whole
`ImageLoader` pipeline with a fake `NetworkClient` and a decoder that needs no Skia: loads from the network, memory
and disk cache, HTTP and decoder errors, and 30 loads at once. Decoding real images waits for the skiko port.

## Lines changed because of DotKt 0.9.41

DotKt compiles the first four without an error and gets them wrong at run time. `clr/scripts/find-dotkt-bugs.py` finds
the first three in the compiler's input, and CI fails on them.

- **`Int + Long` inside a comparison** gets the type of its left operand (`InvalidCastException`). `Long + Int` works.
  One site: Okio's `internal/Buffer.kt` (`commonReadUtf8`).
- **`substring(start)` passed directly as a `CharSequence`** (`EntryPointNotFoundException`), as in
  `line.substring(n).split(' ')`. With an explicit end it works. One site: `DiskLruCache.readJournalLine`, which broke
  the disk cache after every restart.
- **A suspend call in a `try` in a loop** runs once. `DeDupeConcurrentRequestStrategy` has that shape, so its `try`
  moved into a function of its own.
- **A reference to a private nested class's constructor** (`::RealEditor`) is emitted where the constructor is
  inaccessible (`MethodAccessException`): `RealDiskCache`, `collections.nonJvmCommon.kt`. Lambdas work.
- `okio.ArrayIndexOutOfBoundsException` is a typealias, because its parent is the sealed
  `System.IndexOutOfRangeException` on the CLR (`TypeLoadException`).

## Other observations

- `okio.Path.Companion.toPath` must be imported explicitly inside package `okio` (same as on other
  targets; not a DotKt issue).
- Projected CLR methods returning `string` come back as `String?` (`Path.GetFileName`).
- An `expect` in an intermediate source set (Okio's `nonJvmMain`, Coil's `nonAndroidMain`) has to be
  rewritten for the flat common/platform split; this is the only class of source change needed so far.
- `@Poko` (Coil's generated `equals`/`hashCode`/`toString`) is a compiler plugin that is not run on the
  CLR yet, so `BitmapImage`, `ColorImage` and other `@Poko` classes use identity equality.
