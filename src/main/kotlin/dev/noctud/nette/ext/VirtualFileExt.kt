package dev.noctud.nette.ext

import com.intellij.openapi.vfs.VirtualFile

/** How far this file is from the directory, counted in characters of their paths as the Latte plugin does. */
fun VirtualFile.distanceTo(dir: VirtualFile): Int {
    val path = parent?.path ?: return Int.MAX_VALUE
    val common = path.commonPrefixWith(dir.path).length
    return path.length + dir.path.length - 2 * common
}
