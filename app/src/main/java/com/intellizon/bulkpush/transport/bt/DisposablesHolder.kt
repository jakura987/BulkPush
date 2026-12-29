package com.intellizon.bulkpush.transport.bt

import io.reactivex.disposables.Disposable


sealed class DisposablesHolder {
    private val controller: MutableList<Disposable> = mutableListOf()

    fun add(disposable: Disposable) {
        synchronized(this) {
            controller.add(disposable)
        }
    }

    fun clear() {
        synchronized(this) {

            controller.forEach {
                if (it.isDisposed.not())
                    it.dispose()
            }
            controller.clear()
        }
    }

}
