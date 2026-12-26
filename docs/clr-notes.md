# Coil on the CLR (DotKt): notes

Branch `clr/dotkt` of BierDav/coil builds Coil from this checkout for .NET with DotKt (SDK `DotKt.Sdk.Mpp` 0.9.42-bierdav.6),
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
| `clr/CoilComposeCore` | `coil-compose-core` | `DotKtX.Coil3.Compose.Core` | yes |
| `clr/CoilCompose` | `coil-compose` | `DotKtX.Coil3.Compose` | yes |
| `clr/CoilNetworkKtor3` | `coil-network-ktor3` | `DotKtX.Coil3.Network.Ktor3` | yes |
| `clr/CoilSvg` | `coil-svg` | `DotKtX.Coil3.Svg` | yes |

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
- coil-network-ktor3: `commonMain` + `clrMain`, which copies the response channel to Okio itself, so that
  kotlinx-io-okio is not needed. ktor comes from BierDav/ktor, release `ci-clr-dotkt`. `nativeMain` only holds an
  `@EagerInitialization` service-loader hook (Kotlin/Native only), so register
  `KtorNetworkFetcherFactory()` in the `ImageLoader` components explicitly.
- coil-svg: `commonMain` + `nonAndroidMain` + `nonJvmCommonMain`. Add `SvgDecoder.Factory()` to the components, too.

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

## Skia and Compose UI

`DotKtX.JetBrains.Skiko` and the `DotKtX.AndroidX.Compose.*` packages come from BierDav/dotktx.compose, branch
`clr/compose-ui`, release `ci-clr-compose-ui-94`. `clr/scripts/fetch-compose.sh` downloads them to `artifacts/feed`, and
libskiko for this machine to `artifacts/native`; run it before a local build. An app needs both that package feed and
libskiko next to its executable. coil-compose needs no `foundation` package, only `foundation-layout`: its one
`foundation` import was for a KDoc link.

### Memory of decoded bitmaps

Nothing closes a decoded bitmap; it is freed after a garbage collection. The collector sees only the small object that owns
the pixels, so skiko reports their size to it (`GC.AddMemoryPressure`) and starts a collection itself after 8 MB of new
pixels, at most every 250 ms. That needs `DotKtX.JetBrains.Skiko` 0.2.0-bierdav.84 or newer. **Coil does not report sizes any
more**; up to 0.1.0-bierdav.21 it did, and with a newer skiko they count twice, which only costs collections (129 instead of
73 in the test below).

1200 loads of 1080p JPEGs at 320x210 (262 KB each) with a 32 MB cache, one after the other, as a NativeAOT executable on
linux-x64 in CI. Not measured on a TV. In MB, several runs each:

| | highest during the run | at the end, collected, freed memory returned |
|---|---|---|
| nobody reports sizes | 369 | |
| Coil reports them | 117 to 147 | 68 |
| both report them | 93 to 119 | 64 to 75 |
| skiko reports them | 77 to 110 | 68 to 82 |

The process has 11 MB before the first image and 32 after one. 145 bitmaps (38 MB) stay in the caches. Equal settings differ
by 30 MB, because malloc keeps freed memory.

**Skiko's own collections matter only in an app with a larger .NET heap.** With a small one the runtime collects by itself
(67 of 73 times). With more, it waits longer, and each collection costs more. One run per line, so read differences below
about 30 MB or 5 % as noise:

| .NET heap of the app | skiko's setting | highest, MB | collections | CPU time |
|---|---|---|---|---|
| 50 MB | off | 168 | 17 | 13.6 s |
| | 8 MB, 250 ms (default) | 171 | 40 | 15.0 s |
| | 8 MB, 1000 ms | 152 | 23 | 13.7 s |
| 100 MB | off | 266 | 9 | 13.8 s |
| | 8 MB, 250 ms (default) | 209 | 40 | 17.2 s |
| | 16 MB, 250 ms | 243 | 20 | 15.4 s |
| | 8 MB, 1000 ms | 236 | 13 | 14.2 s |

- **For a TV, try `NativeReleaseQueue.minPixelCollectIntervalMillis = 1000`**: about half the gain for an eighth of the CPU time.
- **A cache of 8 MB** instead of 32 saves more than any of these settings: 71 MB at the highest, 44 at the end.
- `DOTNET_gcConcurrent=0`, `DOTNET_GCConserveMemory=9` and one malloc arena gave no difference beyond the variation.
  Making malloc return large blocks at once (`MALLOC_MMAP_THRESHOLD_`) cost 4 ms per image.
- **Do not close bitmaps that the cache drops.** Coil moves them to its weak cache and may hand them out again, and painters
  may still draw them. Nothing counts these users.
- **Set the cache size in the app.** Coil's default is 15 % of an assumed 512 MB, 77 MB.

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
and disk cache, HTTP and decoder errors, and 30 loads at once.

`clr/tests/ImageSmoke` decodes PNG, WebP, GIF and JPEG with skiko, scales, loads 60 1080p JPEGs at once, decodes
2000x3000 posters to 200x300, loads through ktor from a local server and from the disk cache, draws an SVG, and checks
that decoded bitmaps are freed: nothing closes them, so they go with the garbage collection. It also checks the pixels
that `AsyncImage` and `SubcomposeAsyncImage` draw in a Compose scene. CI runs both tests on .NET and as NativeAOT
executables.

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
- **A function value passed as a `fun interface`** does not build across assemblies and fails at run time within one.
  One site: `setSingletonImageLoaderFactory`, which now passes a lambda.
- **`map?.get(k)` and other `?.` calls that return a nullable number or Boolean from generic code** give a wrong value. No
  site in Coil or Okio. `clr/scripts/check-il.py` runs ILVerify over the packages, and CI fails on any finding.
- **In a suspend function, `x ?: return`, `x!!` and similar expressions run too early**: once before a `for` loop over a
  range or an array, and before the operands to their left. `clr/scripts/find-dotkt-bugs.py` finds both; its header has
  the exact rule. No site in Coil or Okio.
- `okio.ArrayIndexOutOfBoundsException` is a typealias, because its parent is the sealed
  `System.IndexOutOfRangeException` on the CLR (`TypeLoadException`).

## Other observations

- `okio.Path.Companion.toPath` must be imported explicitly inside package `okio` (same as on other
  targets; not a DotKt issue).
- Projected CLR methods returning `string` come back as `String?` (`Path.GetFileName`).
- An `expect` in an intermediate source set (Okio's `nonJvmMain`, Coil's `nonAndroidMain`) has to be
  rewritten for the flat common/platform split; this is the only class of source change needed so far.
- `@Poko` is a compiler plugin that DotKt's kotc does not run. Without its `equals`, Compose sees a rebuilt
  `ImageRequest` as a new one and loads the image again on every recomposition. `clr/scripts/expand-poko.py` writes the
  members into the classes; run it again after an upstream update.
