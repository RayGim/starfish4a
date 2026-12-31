package mobi.pocketcad.starfish4a.utils

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import mobi.pocketcad.starfish4a.repository.LoggerRepository

class OctoPrintMdnsAdvertiser(
    private val context: Context,
    private val logger: LoggerRepository
) {
    companion object {
        const val SERVICE_TYPE = "_octoprint._tcp."
        const val DEFAULT_PORT = 5000
    }

    private enum class State {
        IDLE,
        REGISTERING,
        REGISTERED,
        UNREGISTERING
    }

    private val lock = Any()
    private val nsdManager: NsdManager? by lazy {
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    }

    private var state = State.IDLE
    private var activeListener: NsdManager.RegistrationListener? = null
    private var requestedServiceName: String? = null
    private var activePort: Int = DEFAULT_PORT
    private var desiredServiceName: String? = null
    private var desiredPort: Int = DEFAULT_PORT

    fun start(serviceName: String, port: Int = DEFAULT_PORT) {
        val sanitized = PrinterAliasHelper.resolveEffectiveAlias(
            customAlias = serviceName,
            defaultName = PrinterAliasHelper.FALLBACK_NAME
        )
        synchronized(lock) {
            desiredServiceName = sanitized
            desiredPort = port
            when (state) {
                State.IDLE -> registerLocked(sanitized, port)
                State.REGISTERED -> {
                    if (requestedServiceName == sanitized && activePort == port) return
                    unregisterLocked()
                }
                State.REGISTERING, State.UNREGISTERING -> {
                    // Handled when the in-flight NsdManager callback finishes.
                }
            }
        }
    }

    fun updateServiceName(serviceName: String, port: Int = DEFAULT_PORT) {
        synchronized(lock) {
            if (desiredServiceName == null && state == State.IDLE) return
        }
        start(serviceName, port)
    }

    fun stop() {
        synchronized(lock) {
            desiredServiceName = null
            when (state) {
                State.REGISTERED -> unregisterLocked()
                State.IDLE, State.REGISTERING, State.UNREGISTERING -> {
                    // If REGISTERING, callback will immediately unregister.
                }
            }
        }
    }

    private fun registerLocked(serviceName: String, port: Int) {
        val manager = nsdManager
        if (manager == null) {
            logger.log(this) { "NsdManager is unavailable on this device; skipping mDNS registration." }
            state = State.IDLE
            return
        }

        val serviceInfo = NsdServiceInfo().apply {
            this.serviceName = serviceName
            this.serviceType = SERVICE_TYPE
            this.port = port
            try {
                setAttribute("path", "/")
                setAttribute("app", DeviceStatusPayload.APP_NAME)
                setAttribute("status_port", DeviceStatusServer.DEFAULT_PORT.toString())
            } catch (_: Exception) {
                // Ignore TXT attribute errors on older vendor implementations.
            }
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                synchronized(lock) {
                    if (activeListener !== this) return
                    state = State.REGISTERED
                    logger.log(this@OctoPrintMdnsAdvertiser) {
                        "Registered mDNS service '${info.serviceName}' ($SERVICE_TYPE:$port)"
                    }
                    val target = desiredServiceName
                    if (target == null || target != serviceName || desiredPort != port) {
                        unregisterLocked()
                    }
                }
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                synchronized(lock) {
                    if (activeListener !== this) return
                    logger.log(this@OctoPrintMdnsAdvertiser) {
                        "mDNS registration failed for '$serviceName' (error=$errorCode)"
                    }
                    activeListener = null
                    requestedServiceName = null
                    state = State.IDLE
                }
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) {
                synchronized(lock) {
                    if (activeListener !== this) return
                    logger.log(this@OctoPrintMdnsAdvertiser) {
                        "Unregistered mDNS service '${info.serviceName}'"
                    }
                    activeListener = null
                    requestedServiceName = null
                    state = State.IDLE
                    val target = desiredServiceName
                    if (target != null) {
                        registerLocked(target, desiredPort)
                    }
                }
            }

            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                synchronized(lock) {
                    if (activeListener !== this) return
                    logger.log(this@OctoPrintMdnsAdvertiser) {
                        "mDNS unregistration failed (error=$errorCode)"
                    }
                    activeListener = null
                    requestedServiceName = null
                    state = State.IDLE
                    val target = desiredServiceName
                    if (target != null) {
                        registerLocked(target, desiredPort)
                    }
                }
            }
        }

        activeListener = listener
        requestedServiceName = serviceName
        activePort = port
        state = State.REGISTERING
        try {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            logger.log(this) { "Failed to start mDNS registration: $e" }
            activeListener = null
            requestedServiceName = null
            state = State.IDLE
        }
    }

    private fun unregisterLocked() {
        val manager = nsdManager
        val listener = activeListener
        if (manager == null || listener == null) {
            activeListener = null
            requestedServiceName = null
            state = State.IDLE
            return
        }
        state = State.UNREGISTERING
        try {
            manager.unregisterService(listener)
        } catch (e: Exception) {
            logger.log(this) { "Failed to unregister mDNS service: $e" }
            activeListener = null
            requestedServiceName = null
            state = State.IDLE
            val target = desiredServiceName
            if (target != null) {
                registerLocked(target, desiredPort)
            }
        }
    }
}
