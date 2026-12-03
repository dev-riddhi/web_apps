package com.webapp.riddhiramansarkar.com.model

class WebTaskNode(
    val siteId: String,
    var siteName: String,
    var url: String,
    var iconBytes: ByteArray? = null,
    var keepRunningMode: SiteKeepRunningMode = SiteKeepRunningMode.DEFAULT,
    var lockSite: Boolean = false,
    var hideSite: Boolean = false,
    var prev: WebTaskNode? = null,
    var next: WebTaskNode? = null
)

class WebTaskLinkedList {
    var head: WebTaskNode? = null
        private set
    var tail: WebTaskNode? = null
        private set
    private var count = 0

    val size: Int get() = count

    fun addOrUpdate(
        siteId: String,
        siteName: String,
        url: String,
        iconBytes: ByteArray?,
        keepRunningMode: SiteKeepRunningMode,
        lockSite: Boolean = false,
        hideSite: Boolean = false
    ): WebTaskNode {
        val existing = find(siteId)
        if (existing != null) {
            existing.siteName = siteName
            existing.url = url
            if (iconBytes != null) existing.iconBytes = iconBytes
            existing.keepRunningMode = keepRunningMode
            existing.lockSite = lockSite
            existing.hideSite = hideSite
            moveToTail(existing)
            return existing
        }
        val newNode = WebTaskNode(
            siteId = siteId,
            siteName = siteName,
            url = url,
            iconBytes = iconBytes,
            keepRunningMode = keepRunningMode,
            lockSite = lockSite,
            hideSite = hideSite
        )
        if (head == null) {
            head = newNode
            tail = newNode
        } else {
            tail?.next = newNode
            newNode.prev = tail
            tail = newNode
        }
        count++
        return newNode
    }

    fun remove(siteId: String): WebTaskNode? {
        val node = find(siteId) ?: return null
        if (node.prev != null) {
            node.prev?.next = node.next
        } else {
            head = node.next
        }
        if (node.next != null) {
            node.next?.prev = node.prev
        } else {
            tail = node.prev
        }
        node.prev = null
        node.next = null
        count--
        return node
    }

    fun find(siteId: String): WebTaskNode? {
        var curr = head
        while (curr != null) {
            if (curr.siteId == siteId) return curr
            curr = curr.next
        }
        return null
    }

    fun moveToTail(node: WebTaskNode) {
        if (tail === node) return
        if (node.prev != null) {
            node.prev?.next = node.next
        } else {
            head = node.next
        }
        if (node.next != null) {
            node.next?.prev = node.prev
        }
        node.prev = tail
        node.next = null
        tail?.next = node
        tail = node
    }

    fun toList(): List<WebTaskNode> {
        val list = mutableListOf<WebTaskNode>()
        var curr = head
        while (curr != null) {
            list.add(curr)
            curr = curr.next
        }
        return list
    }

    fun clear() {
        head = null
        tail = null
        count = 0
    }
}
