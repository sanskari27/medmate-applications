-- One upload can hold several photos or PDFs. Existing uploads become page 0.

CREATE TABLE prescription_upload_page (
    id UUID PRIMARY KEY,
    upload_id UUID NOT NULL REFERENCES prescription_upload (id) ON DELETE CASCADE,
    page_index INTEGER NOT NULL,
    file_name VARCHAR(120) NOT NULL,
    content_type VARCHAR(32) NOT NULL,
    object_key TEXT NOT NULL,
    CONSTRAINT prescription_upload_page_index UNIQUE (upload_id, page_index),
    CONSTRAINT prescription_upload_page_object_key UNIQUE (object_key),
    CONSTRAINT prescription_upload_page_order CHECK (page_index BETWEEN 0 AND 9),
    CONSTRAINT prescription_upload_page_type CHECK (
        content_type IN ('application/pdf', 'image/jpeg', 'image/png', 'image/webp')
    ),
    CONSTRAINT prescription_upload_page_name CHECK (length(file_name) BETWEEN 1 AND 120)
);

INSERT INTO prescription_upload_page (
    id, upload_id, page_index, file_name, content_type, object_key)
SELECT gen_random_uuid(), id, 0, file_name, content_type, object_key
FROM prescription_upload;
