package com.liliplayer.tv.data.parser

import com.liliplayer.tv.domain.Program
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.SAXParserFactory

/** XMLTV akışını belleğe tümüyle almadan okur; yalnızca istenen kanal ve zaman aralığını tutar. */
object XmltvParser {

    fun parse(input: InputStream, channels: Set<String>, from: Long, until: Long): Map<String, List<Program>> {
        val result = HashMap<String, MutableList<Program>>()
        val handler = object : DefaultHandler() {
            private var channel: String? = null
            private var start = 0L
            private var end = 0L
            private var tag = ""
            private val title = StringBuilder()
            private val description = StringBuilder()

            override fun startElement(uri: String?, local: String?, name: String, attrs: Attributes) {
                tag = name
                if (name != "programme") return
                val id = attrs.getValue("channel")
                start = time(attrs.getValue("start"))
                end = time(attrs.getValue("stop"))
                channel = id?.takeIf { it in channels && end > from && start < until }
                title.setLength(0)
                description.setLength(0)
            }

            override fun characters(ch: CharArray, offset: Int, length: Int) {
                if (channel == null) return
                if (tag == "title") title.append(ch, offset, length)
                if (tag == "desc") description.append(ch, offset, length)
            }

            override fun endElement(uri: String?, local: String?, name: String) {
                tag = ""
                if (name != "programme") return
                val id = channel ?: return
                result.getOrPut(id) { ArrayList() }
                    .add(Program(title.toString().trim(), description.toString().trim(), start, end))
                channel = null
            }

            // Harici DTD indirilmesin.
            override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))
        }
        SAXParserFactory.newInstance().newSAXParser().parse(input, handler)
        return result.mapValues { entry -> entry.value.sortedBy { it.start } }
    }

    fun time(value: String?): Long {
        if (value == null || value.length < 14) return 0
        val zone = value.substring(14).trim()
        val format = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)
        format.timeZone = TimeZone.getTimeZone(if (zone.length == 5) "GMT$zone" else "UTC")
        return runCatching { format.parse(value.substring(0, 14))!!.time }.getOrDefault(0)
    }
}
