@file:OptIn(ExperimentalWasmJsInterop::class)

package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.js.ExperimentalWasmJsInterop

/**
 * IndexedDB, not localStorage: a working-resolution image can exceed localStorage's entire quota.
 * [op]: 0 read, 1 write, 2 delete, 3 list keys (newline-joined). One transaction per call, so each entry is atomic.
 */
private fun checkpointTransaction(op: Int, key: String, value: String, success: (String?) -> Unit,
    failure: (String) -> Unit): Unit = js(
    """{
        let finished = false;
        let db;
        const fail = error => {
            if (finished) return;
            finished = true;
            if (db) db.close();
            failure(String(error || 'Workspace storage failed'));
        };
        try {
            const open = indexedDB.open('stencil-artist-workspace', 1);
            open.onupgradeneeded = () => open.result.createObjectStore('checkpoint');
            open.onerror = () => fail(open.error);
            open.onblocked = () => fail('Workspace database is blocked');
            open.onsuccess = () => {
                db = open.result;
                if (finished) { db.close(); return; }
                try {
                    const tx = db.transaction('checkpoint', op === 0 || op === 3 ? 'readonly' : 'readwrite');
                    const store = tx.objectStore('checkpoint');
                    const request = op === 1 ? store.put(value, key)
                        : op === 2 ? store.delete(key)
                        : op === 3 ? store.getAllKeys()
                        : store.get(key);
                    let result = null;
                    request.onsuccess = () => {
                        if (op === 0) result = request.result ?? null;
                        else if (op === 3) result = request.result.join('\n');
                    };
                    tx.onabort = () => fail(tx.error);
                    tx.onerror = () => fail(tx.error);
                    tx.oncomplete = () => {
                        if (finished) return;
                        finished = true;
                        db.close();
                        success(result);
                    };
                } catch (e) { fail(e); }
            };
        } catch (e) { fail(e); }
    }"""
)

private object BrowserWorkspaceStore : WorkspaceStore {
    /** MAIN keeps the original IndexedDB key so checkpoints written before named entries are still read. */
    private fun keyFor(name: String) = if (name == WorkspaceNames.MAIN) "active" else name

    private suspend fun transact(op: Int, key: String, value: String): String? = suspendCoroutine { continuation ->
        checkpointTransaction(op, key, value, { continuation.resume(it) },
            { continuation.resumeWithException(IllegalStateException(it)) })
    }
    override suspend fun read(name: String): String? = transact(0, keyFor(name), "")
    override suspend fun write(name: String, value: String) { transact(1, keyFor(name), value) }
    override suspend fun delete(name: String) { transact(2, keyFor(name), "") }
    override suspend fun names(): List<String> =
        transact(3, "", "").orEmpty().split('\n').filter { it.startsWith(WorkspaceNames.SOURCE_PREFIX) }
}

@Composable
internal actual fun rememberWorkspaceStore(): WorkspaceStore = remember { BrowserWorkspaceStore }
