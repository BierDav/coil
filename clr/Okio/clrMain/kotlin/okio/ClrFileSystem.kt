/*
 * Copyright (C) 2020 Square, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package okio

import okio.Path.Companion.toPath
import System.IO.Directory as ClrDirectory
import System.IO.File as ClrFile
import System.IO.FileAccess
import System.IO.FileMode
import System.IO.FileShare
import System.IO.FileStream
import System.IO.SeekOrigin

/**
 * CLR replacement for okio's `PosixFileSystem` (nativeMain), on top of `System.IO`.
 *
 * Written for DotKt: no POSIX cinterop exists on the CLR, so the host file system is
 * `System.IO.File`/`Directory`/`FileStream`. A Kotlin `ByteArray` is
 * an `sbyte[]` on the CLR; `asUByteArray()` views the same storage as the `byte[]` that streams take.
 */
internal object ClrFileSystem : FileSystem() {
  override fun canonicalize(path: Path): Path {
    val full = System.IO.Path.GetFullPath(path.toString())
    if (!ClrFile.Exists(full) && !ClrDirectory.Exists(full)) throw FileNotFoundException("no such file: $path")
    return full.toPath()
  }

  override fun metadataOrNull(path: Path): FileMetadata? {
    val p = path.toString()
    return when {
      ClrFile.Exists(p) -> {
        val info = System.IO.FileInfo(p)
        FileMetadata(
          isRegularFile = true,
          isDirectory = false,
          size = info.Length,
          lastModifiedAtMillis = ClrFile.GetLastWriteTimeUtc(p).Subtract(System.DateTime.UnixEpoch).TotalMilliseconds.toLong(),
        )
      }
      ClrDirectory.Exists(p) -> FileMetadata(
        isRegularFile = false,
        isDirectory = true,
        lastModifiedAtMillis = ClrDirectory.GetLastWriteTimeUtc(p).Subtract(System.DateTime.UnixEpoch).TotalMilliseconds.toLong(),
      )
      else -> null
    }
  }

  override fun list(dir: Path): List<Path> =
    listOrNull(dir) ?: throw FileNotFoundException("no such directory: $dir")

  override fun listOrNull(dir: Path): List<Path>? {
    val p = dir.toString()
    if (!ClrDirectory.Exists(p)) return null
    val result = mutableListOf<Path>()
    for (entry in ClrDirectory.GetFileSystemEntries(p)) {
      result += dir / System.IO.Path.GetFileName(entry)!!
    }
    result.sort()
    return result
  }

  override fun openReadOnly(file: Path): FileHandle {
    if (!ClrFile.Exists(file.toString())) throw FileNotFoundException("no such file: $file")
    return ClrFileHandle(false, FileStream(file.toString(), FileMode.Open, FileAccess.Read, FileShare.ReadWrite))
  }

  override fun openReadWrite(file: Path, mustCreate: Boolean, mustExist: Boolean): FileHandle {
    require(!mustCreate || !mustExist) { "Cannot require mustCreate and mustExist at the same time." }
    val mode = when {
      mustCreate -> FileMode.CreateNew
      mustExist -> FileMode.Open
      else -> FileMode.OpenOrCreate
    }
    return ClrFileHandle(true, openStream(file, mode, FileAccess.ReadWrite))
  }

  override fun source(file: Path): Source = openReadOnly(file).closingAfter { source() }

  override fun sink(file: Path, mustCreate: Boolean): Sink {
    val stream = openStream(file, if (mustCreate) FileMode.CreateNew else FileMode.Create, FileAccess.Write)
    return ClrFileHandle(true, stream).closingAfter { sink() }
  }

  override fun appendingSink(file: Path, mustExist: Boolean): Sink {
    if (mustExist && !ClrFile.Exists(file.toString())) throw IOException("$file doesn't exist.")
    val handle = ClrFileHandle(true, openStream(file, FileMode.OpenOrCreate, FileAccess.ReadWrite))
    return handle.closingAfter { appendingSink() }
  }

  override fun createDirectory(dir: Path, mustCreate: Boolean) {
    val p = dir.toString()
    if (ClrDirectory.Exists(p)) {
      if (mustCreate) throw IOException("$dir already exists.")
      return
    }
    if (ClrFile.Exists(p)) throw IOException("$dir is a file")
    val parent = dir.parent
    if (parent != null && !ClrDirectory.Exists(parent.toString())) throw IOException("failed to create directory: $dir")
    ClrDirectory.CreateDirectory(p)
  }

  override fun atomicMove(source: Path, target: Path) {
    val s = source.toString()
    val t = target.toString()
    when {
      ClrFile.Exists(s) -> ClrFile.Move(s, t, true)
      ClrDirectory.Exists(s) -> ClrDirectory.Move(s, t)
      else -> throw FileNotFoundException("no such file: $source")
    }
  }

  override fun delete(path: Path, mustExist: Boolean) {
    val p = path.toString()
    when {
      ClrFile.Exists(p) -> ClrFile.Delete(p)
      ClrDirectory.Exists(p) -> {
        if (ClrDirectory.GetFileSystemEntries(p).size != 0) throw IOException("failed to delete $path: directory not empty")
        ClrDirectory.Delete(p)
      }
      mustExist -> throw FileNotFoundException("no such file: $path")
    }
  }

  override fun createSymlink(source: Path, target: Path) {
    ClrFile.CreateSymbolicLink(source.toString(), target.toString())
  }

  /** Opens a stream on this handle and closes the handle, which then releases the file when the stream closes. */
  private inline fun <T> FileHandle.closingAfter(open: FileHandle.() -> T): T = use { it.open() }

  private fun openStream(file: Path, mode: FileMode, access: FileAccess): FileStream {
    try {
      return FileStream(file.toString(), mode, access, FileShare.ReadWrite)
    } catch (e: Throwable) {
      throw IOException("failed to open $file: ${e.message}", e)
    }
  }

  override fun toString() = "ClrFileSystem"
}

internal class ClrFileHandle(
  readWrite: Boolean,
  private val stream: FileStream,
) : FileHandle(readWrite) {
  override fun protectedSize(): Long = stream.Length

  override fun protectedRead(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int): Int {
    stream.Seek(fileOffset, SeekOrigin.Begin)
    val read = stream.Read(array.asUByteArray(), arrayOffset, byteCount)
    return if (read == 0 && byteCount > 0) -1 else read
  }

  override fun protectedWrite(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) {
    stream.Seek(fileOffset, SeekOrigin.Begin)
    stream.Write(array.asUByteArray(), arrayOffset, byteCount)
  }

  override fun protectedFlush() {
    stream.Flush()
  }

  override fun protectedResize(size: Long) {
    stream.SetLength(size)
  }

  override fun protectedClose() {
    stream.Dispose()
  }
}
