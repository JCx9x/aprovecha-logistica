alter table verification_documents
    add column original_filename text not null default 'documento',
    add column content_type text not null default 'application/octet-stream',
    add column size_bytes bigint not null default 0,
    add column rejection_reason text,
    add column reviewed_at timestamptz,
    add column created_at timestamptz not null default now();

alter table verification_documents
    add constraint verification_documents_size_bytes_ck
        check (size_bytes >= 0);
