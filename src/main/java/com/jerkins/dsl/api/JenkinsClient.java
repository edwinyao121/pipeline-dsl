package com.jerkins.dsl.api;

public interface JenkinsClient {
    JenkinsSyntaxResult validateDeclarativePipeline(String jenkinsfile);

    JenkinsExecution submit(String jenkinsfile);
}
