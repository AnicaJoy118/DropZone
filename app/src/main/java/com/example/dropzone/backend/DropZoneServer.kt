package com.example.dropzone.backend

import fi.iki.elonen.NanoHTTPD

class DropZoneServer(port: Int = 8080) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        return newFixedLengthResponse(
            Response.Status.OK,
            MIME_PLAINTEXT,
            "DropZone server is running!"
        )
    }
}