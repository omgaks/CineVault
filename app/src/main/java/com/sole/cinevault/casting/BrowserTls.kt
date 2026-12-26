package com.sole.cinevault.casting

import android.content.Context
import android.security.KeyChain
import java.net.*
import java.security.*
import java.security.cert.X509Certificate
import javax.net.ssl.*

/** No embedded private key or trust override. Run only after Android's certificate chooser. */
internal fun openBrowserTls(context: Context, alias: String, host: String): SSLServerSocket {
    require(host.matches(Regex("[a-z0-9][a-z0-9.-]{1,251}[a-z0-9]")) && ".." !in host)
    val chain = checkNotNull(KeyChain.getCertificateChain(context, alias))
    val key = checkNotNull(KeyChain.getPrivateKey(context, alias))
    val leaf = chain.first()
    leaf.checkValidity()
    require(leaf.basicConstraints < 0 && leaf.extendedKeyUsage?.contains("1.3.6.1.5.5.7.3.1") == true)
    require(leaf.subjectAlternativeNames?.any { it[0] == 2 && host.equals(it[1] as? String, true) } == true)
    val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    trust.init(null as KeyStore?)
    trust.trustManagers.filterIsInstance<X509TrustManager>().single().checkServerTrusted(chain, leaf.publicKey.algorithm)
    val address = InetAddress.getAllByName(host).filterIsInstance<Inet4Address>().distinct().single()
    require(address.isSiteLocalAddress && NetworkInterface.getByInetAddress(address)?.isUp == true)
    val manager = object : X509ExtendedKeyManager() {
        override fun chooseServerAlias(type: String, issuers: Array<out Principal>?, socket: Socket?) =
            alias.takeIf { type == key.algorithm }
        override fun chooseEngineServerAlias(type: String, issuers: Array<out Principal>?, engine: SSLEngine?) =
            chooseServerAlias(type, issuers, null)
        override fun getServerAliases(type: String, issuers: Array<out Principal>?) =
            if (type == key.algorithm) arrayOf(alias) else null
        override fun getCertificateChain(name: String): Array<X509Certificate>? = chain.takeIf { name == alias }
        override fun getPrivateKey(name: String): PrivateKey? = key.takeIf { name == alias }
        override fun getClientAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
        override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? = null
    }
    val tls = SSLContext.getInstance("TLS")
    tls.init(arrayOf(manager), null, null)
    val socket = tls.serverSocketFactory.createServerSocket(0, 6, address) as SSLServerSocket
    socket.enabledProtocols = socket.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
    return socket
}
