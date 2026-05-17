-- product.source_mapping_version_id also lacks CASCADE, blocking version deletes when
-- IngestionWorkerIT leaves products after its last test before MappingControllerIT teardown.
ALTER TABLE product
    DROP CONSTRAINT product_source_mapping_version_id_fkey,
    ADD CONSTRAINT product_source_mapping_version_id_fkey
        FOREIGN KEY (source_mapping_version_id) REFERENCES mapping_version (id) ON DELETE SET NULL;
