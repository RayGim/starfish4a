package mobi.pocketcad.starfish4a.serial

class VSPPty {
    init {
        System.loadLibrary("vsp-pty")
    }

    external fun setVSPListener(listener: VSPListener)
    external fun writeData(data: ByteArray)
    external fun getBaudrate(data: Int): Int
    external fun runPtyThread(serialPipePath: String)
    external fun cancelPtyThread()
    external fun createEventPipe(eventPipePath: String)

}