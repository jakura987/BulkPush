package com.intellizon.bulkpush.transport.communication.impl.communicator.serial


/**
 * if we use a direct communication layer like BluetoothSocket,we need this module to control written process.
 * now we use ble, so we don't need this module until we use other communication layer.
 *
 * */
class SDUWriter : AutoCloseable {
//    private val workerExecutor: ExecutorService = Executors.newSingleThreadExecutor()
//
//    /**
//     * @return 指示当前是否在发送指令的过程中
//     */
//    var isWriting: Boolean = false
//        private set
//    var isClose: Boolean = false
//        private set
//
//    @Throws(IOException::class)
//    private fun doWrite(address: String?, buffer: ByteArray) {
//        isWriting = true
//        val len = buffer.size
//
//        if (MsgManager.getInstance().write(address, buffer) !== len) {
//            Timber.tag(TAG).i("doWrite failed and try again by reset ")
//            MsgManager.getInstance().flush()
//            if (MsgManager.getInstance().write(address, buffer) !== len) { //retry
//                isWriting = false
//                throw IOException("TLM Write error!")
//            }
//        }
//        Timber.tag(TAG).i("TTTTT doWrite success:%s", ByteUtil.bytesToHex(buffer))
//        isWriting = false
//    }
//
//    override fun close() {
//        if (!isClose) {
//            Timber.tag(TAG).i("writer closed")
//            workerExecutor.shutdown()
//            isClose = true
//        }
//    }
//
//
//    fun write(address: String?, sdu: SDU) {
//        workerExecutor.submit {
//            try {
//                doWrite(address, sdu.toBytes())
//            } catch (e: Exception) {
//                Timber.tag(TAG).e(e, "get a write error")
//            }
//        }
//    }
//
//    fun reset() {
////        MsgManager.getInstance().flush()
//    }

    override fun close() {
    }

    companion object {
        private const val TAG = "SDUWriter"
    }
}
