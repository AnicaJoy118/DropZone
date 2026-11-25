
const express = require("express");
const multer = require("multer");
const cors = require("cors");
const path = require("path");
const fs = require("fs");
const crypto = require("crypto");

const app = express();
const PORT = 3000;

/* Middleware */
app.use(cors());
app.use(express.json());

/* Create uploads folder */
const uploadFolder = path.join(__dirname, "uploads");

if (!fs.existsSync(uploadFolder)) {
    fs.mkdirSync(uploadFolder);
}

/* Configure file storage */
const storage = multer.diskStorage({
    destination: (req, file, cb) => {
        cb(null, uploadFolder);
    },

    filename: (req, file, cb) => {
        const uniqueName =
            `${Date.now()}-${crypto.randomUUID()}${path.extname(file.originalname)}`;

        cb(null, uniqueName);
    }
});

/* Configure Multer */
const upload = multer({
    storage: storage,
    limits: {
        fileSize: 100 * 1024 * 1024
    }
});

/* Test backend connection */
app.get("/", (req, res) => {
    res.json({
        message: "DropZone backend is running!"
    });
});

/* Upload multiple files */
app.post("/api/upload", upload.array("files"), (req, res) => {
    try {
        if (!req.files || req.files.length === 0) {
            return res.status(400).json({
                message: "No files were uploaded."
            });
        }

        const uploadedFiles = req.files.map(file => ({
            originalName: file.originalname,
            storedName: file.filename,
            mimeType: file.mimetype,
            size: file.size,
            url: `/uploads/${encodeURIComponent(file.filename)}`
        }));

        res.status(201).json({
            message: "Files uploaded successfully!",
            files: uploadedFiles
        });

    } catch (error) {
        console.error("Upload error:", error);

        res.status(500).json({
            message: "An error occurred while uploading files."
        });
    }
});

/* Allow access to uploaded files */
app.use("/uploads", express.static(uploadFolder));

/* Handle upload errors */
app.use((error, req, res, next) => {
    if (error instanceof multer.MulterError) {
        return res.status(400).json({
            message: error.code === "LIMIT_FILE_SIZE"
                ? "A file exceeds the 100 MB size limit."
                : error.message
        });
    }

    console.error(error);

    res.status(500).json({
        message: "Something went wrong on the server."
    });
});

/* Start server */
app.listen(PORT, "0.0.0.0", () => {
    console.log(`DropZone backend running at http://localhost:${PORT}`);
});
