package com.modernbank.mcp_server.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.GenericGenerator;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "function_declarations", indexes = @Index(name = "idx_function_name", columnList = "name"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FunctionDeclarationEntity {

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    @Column(columnDefinition = "CHAR(36)")
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tool_id", nullable = false)
    private ToolEntity tool;

    @Column(nullable = false)
    private String name;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String description;

    /**
     * JSON schema or free-form parameters definition (store the Schema.fromJson(...) string).
     * Use @Lob to allow large schemas.
     */
    @Lob
    @Column(columnDefinition = "TEXT")
    private String parametersJson;

    /**
     * Optional list of required parameter names extracted from schema for quick checks.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "function_required_fields", joinColumns = @JoinColumn(name = "function_id"))
    @Column(name = "required_field")
    private List<String> requiredFields;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}