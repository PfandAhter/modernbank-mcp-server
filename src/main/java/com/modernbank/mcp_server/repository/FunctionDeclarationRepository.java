package com.modernbank.mcp_server.repository;


import com.modernbank.mcp_server.entity.FunctionDeclarationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FunctionDeclarationRepository extends JpaRepository<FunctionDeclarationEntity, UUID> {
    Optional<FunctionDeclarationEntity> findByName(String name);
    List<FunctionDeclarationEntity> findByToolId(String toolId);
    Optional<FunctionDeclarationEntity> findByNameAndToolId(String name, String toolId);
    boolean existsByName(String name);
    void deleteByToolId(String toolId);
}