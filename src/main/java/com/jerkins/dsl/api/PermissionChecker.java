package com.jerkins.dsl.api;

public interface PermissionChecker {
    boolean canUseCredential(String user, String credentialId);

    boolean canUseAgentLabel(String user, String label);

    boolean canUseKubeConfig(String user, String kubeConfigId);

    boolean canExecute(String user, DslRecord record);
}
