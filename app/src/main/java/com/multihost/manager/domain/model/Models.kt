package com.multihost.manager.domain.model

enum class Protocol(val label: String, val defaultPort: Int) {
    FTP("FTP", 21),
    FTPS_EXPLICIT("FTPS (explicit)", 21),
    FTPS_IMPLICIT("FTPS (implicit)", 990),
    SFTP("SFTP", 22),
    CPANEL("cPanel API", 2083),
}

enum class Provider(val label: String) {
    INFINITYFREE("InfinityFree"),
    AWARDSPACE("AwardSpace"),
    GOOGIEHOST("GoogieHost"),
    BYETHOST("ByetHost"),
    CPANEL("cPanel hosting"),
    OTHER("Other"),
}

data class HostingAccount(
    val id: Long = 0,
    val name: String,
    val provider: Provider,
    val hostname: String,
    val port: Int,
    val username: String,
    val protocol: Protocol,
    val rootDirectory: String,
    val tag: String,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

data class Website(val domain: String, val remoteDirectory: String, val label: String = "")

data class Activity(
    val id: Long,
    val action: String,
    val description: String,
    val timestamp: Long,
    val success: Boolean,
)

data class Transfer(val id: Long, val fileName: String, val status: String, val progress: Int)
