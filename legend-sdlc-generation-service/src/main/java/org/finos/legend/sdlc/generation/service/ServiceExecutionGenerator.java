// Copyright 2021 Goldman Sachs
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package org.finos.legend.sdlc.generation.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.StreamWriteConstraints;
import com.fasterxml.jackson.core.StreamWriteFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.eclipse.collections.api.RichIterable;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.set.MutableSet;
import org.finos.legend.engine.language.functionJar.generation.FunctionJarArtifactGenerator;
import org.finos.legend.engine.language.pure.compiler.toPureGraph.PureModel;
import org.finos.legend.engine.protocol.pure.m3.function.Function;
import org.finos.legend.engine.protocol.pure.m3.PackageableElement;
import org.finos.legend.engine.protocol.pure.m3.valuespecification.Variable;
import org.finos.legend.engine.protocol.pure.v1.model.context.PureModelContextData;
import org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunner;
import org.finos.legend.engine.language.pure.dsl.service.generation.ServicePlanGenerator;
import org.finos.legend.engine.plan.generation.extension.PlanGeneratorExtension;
import org.finos.legend.engine.plan.generation.transformers.PlanTransformer;
import org.finos.legend.engine.plan.platform.PlanPlatform;
import org.finos.legend.engine.plan.platform.java.JavaSourceHelper;
import org.finos.legend.engine.protocol.pure.PureClientVersions;
import org.finos.legend.engine.protocol.pure.m3.valuespecification.constant.PackageableType;
import org.finos.legend.engine.protocol.pure.v1.PureProtocolObjectMapperFactory;
import org.finos.legend.engine.protocol.pure.v1.model.executionPlan.CompositeExecutionPlan;
import org.finos.legend.engine.protocol.pure.v1.model.executionPlan.ExecutionPlan;
import org.finos.legend.engine.protocol.pure.v1.model.executionPlan.SingleExecutionPlan;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.PureExecution;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.PureMultiExecution;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.Service;
import org.finos.legend.engine.protocol.functionJar.metamodel.FunctionJar;
import org.finos.legend.engine.pure.code.core.PureCoreExtensionLoader;
import org.finos.legend.engine.pure.code.core.LegendPureCoreExtension;
import org.finos.legend.engine.shared.core.operational.errorManagement.EngineException;
import org.finos.legend.pure.generated.Root_meta_external_function_activator_functionJar_FunctionJar;
import org.finos.legend.pure.generated.Root_meta_pure_extension_Extension;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.type.Enum;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.type.Enumeration;
import org.finos.legend.pure.m3.execution.ExecutionSupport;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m3.navigation.function.FunctionDescriptor;
import org.finos.legend.sdlc.generation.GeneratedJavaCode;
import org.finos.legend.sdlc.tools.entity.EntityPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ForkJoinPool;
import javax.lang.model.SourceVersion;
import javax.tools.JavaFileObject;

import static org.finos.legend.pure.generated.platform_pure_essential_meta_graph_pathToElement.Root_meta_pure_functions_meta_pathToElement_String_1__PackageableElement_1_;

public class ServiceExecutionGenerator
{
    private static final Logger LOGGER = LoggerFactory.getLogger(ServiceExecutionGenerator.class);

    private final ListIterable<Service> services;
    private final ListIterable<FunctionJar> functionJars;
    private final PureModel pureModel;
    private final PureModelContextData pureModelContextData;
    private final String packagePrefix;
    private final Path javaSourceOutputDirectory;
    private final Path resourceOutputDirectory;
    private final JsonMapper objectMapper;
    private final String clientVersion;
    private final RichIterable<? extends Root_meta_pure_extension_Extension> extensions;
    private final Iterable<? extends PlanTransformer> transformers;
    private final int parallelism;

    private ServiceExecutionGenerator(ListIterable<Service> services, ListIterable<FunctionJar> functionJars, PureModel pureModel, PureModelContextData pureModelContextData, String packagePrefix, Path javaSourceOutputDirectory, Path resourceOutputDirectory, JsonMapper jsonMapper, String clientVersion, RichIterable<? extends Root_meta_pure_extension_Extension> extensions, Iterable<? extends PlanTransformer> transformers, int parallelism)
    {
        this.services = services;
        this.functionJars = functionJars;
        this.pureModel = pureModel;
        this.pureModelContextData = pureModelContextData;
        this.packagePrefix = packagePrefix;
        this.javaSourceOutputDirectory = javaSourceOutputDirectory;
        this.resourceOutputDirectory = resourceOutputDirectory;
        this.objectMapper = (jsonMapper == null) ? getDefaultJsonMapper() : jsonMapper;
        this.clientVersion = clientVersion;
        this.parallelism = parallelism;
        this.extensions = extensions;
        this.transformers = transformers;
    }

    @Deprecated
    public ServiceExecutionGenerator(Service service, PureModel pureModel, String packagePrefix, Path javaSourceOutputDirectory, Path resourceOutputDirectory, JsonMapper jsonMapper)
    {
        this(Lists.immutable.with(validateService(service)), null, pureModel, null, canonicalizePackagePrefix(packagePrefix), javaSourceOutputDirectory, resourceOutputDirectory, jsonMapper, resolveClientVersion(null), Lists.immutable.empty(), Lists.immutable.empty(), 1);
    }

    public void generateUtil(ExecClassNamesAndEnumerations execClassNamesAndEnums)
    {
        if (execClassNamesAndEnums != null)
        {
            if (execClassNamesAndEnums.enumerations.notEmpty())
            {
                LOGGER.debug("Writing {} enumerations", execClassNamesAndEnums.enumerations.size());
                execClassNamesAndEnums.enumerations.forEach(e -> writeJavaClass(EnumerationClassGenerator.newGenerator(this.packagePrefix).withEnumeration(e).generate()));
                LOGGER.debug("Finished writing enumerations");
            }
            if (execClassNamesAndEnums.executionClassNames.notEmpty())
            {
                writeServiceProviderConfigFile(execClassNamesAndEnums.executionClassNames.sortThis());
            }
        }
    }

    public void generateFunctionJar()
    {
        LOGGER.info("Starting generation of {} function jar", this.functionJars.size());
        ExecClassNamesAndEnumerations execClassNamesAndEnums = this.functionJars.injectInto(null, (accumulator, service) -> ExecClassNamesAndEnumerations.merge(accumulator, generate(service)));
        generateUtil(execClassNamesAndEnums);
        LOGGER.info("Finished generation of {} function jar", this.functionJars.size());
    }

    // Delegates the whole batch to engine: one call runs the LEAF/JOIN fork-join + the ROOT shared-type
    // generation, dependency resolution, and serialization. sdlc only owns validation, exec-class
    // generation, and file writing.
    public void generateService()
    {
        LOGGER.info("Starting generation of {} services", this.services.size());
        if (this.services.isEmpty())
        {
            LOGGER.info("Finished generation of {} services", this.services.size());
            return;
        }

        // Pre-validate service param types and generate main execution classes up front; fail fast
        // before the expensive engine batch runs.
        MutableList<GeneratedJavaCode> mainClasses = Lists.mutable.ofInitialCapacity(this.services.size());
        MutableList<ListIterable<Enumeration<? extends Enum>>> perServiceEnums = Lists.mutable.ofInitialCapacity(this.services.size());
        for (Service service : this.services)
        {
            perServiceEnums.add(validateServiceParameterTypes(service));
            mainClasses.add(ServiceExecutionClassGenerator.newGenerator(this.packagePrefix)
                    .withPlanResourceName(getExecutionPlanResourceName(service.getPath()))
                    .withService(service)
                    .generate());
        }

        ServicePlanGenerator.ServicePlanBatchResult batch = ServicePlanGenerator.generateServiceExecutionPlanBatch(
                Lists.mutable.withAll(this.services),
                this.pureModel,
                this.clientVersion,
                PlanPlatform.JAVA,
                this.packagePrefix,
                this.extensions,
                this.transformers,
                this.parallelism);

        // Per-service artifacts: plan JSON + main execution class.
        ExecClassNamesAndEnumerations names = null;
        for (int i = 0; i < this.services.size(); i++)
        {
            Service service = this.services.get(i);
            writeExecutionPlans(service, batch.perServicePlans.get(i));
            writeJavaClass(mainClasses.get(i));
            names = ExecClassNamesAndEnumerations.merge(names, new ExecClassNamesAndEnumerations(mainClasses.get(i).getClassName(), perServiceEnums.get(i)));
        }

        // Merged Java sources for all services (shared types generated exactly once by the engine).
        if (batch.mergedJavaPlan != null)
        {
            JavaSourceHelper.writeJavaSourceFiles(this.javaSourceOutputDirectory, batch.mergedJavaPlan);
        }

        generateUtil(names);
        LOGGER.info("Finished generation of {} services", this.services.size());
    }

    public void generate()
    {
        generateService();
        generateFunctionJar();
    }

    private void writeExecutionPlan(String servicePath, ExecutionPlan plan)
    {
        writeExecutionPlan(servicePath, null, plan);
    }

    private void writeExecutionPlans(Service service, ExecutionPlan plan)
    {
        String servicePath = service.getPath();
        PureMultiExecution defaultKeyExecution = ServiceExecutionClassGenerator.getDefaultKeyMultiExecution(service);
        if (defaultKeyExecution == null)
        {
            writeExecutionPlan(servicePath, plan);
            return;
        }
        if (!(plan instanceof CompositeExecutionPlan))
        {
            throw new IllegalStateException("Expected a composite execution plan for " + servicePath + ", got: " + plan.getClass().getName());
        }
        Map<String, SingleExecutionPlan> keyPlans = ((CompositeExecutionPlan) plan).executionPlans;
        writeExecutionPlan(servicePath, null, getKeyPlan(keyPlans, defaultKeyExecution.defaultKey, servicePath));
        ServiceExecutionClassGenerator.getKeyedPlans(defaultKeyExecution).forEach(keyedPlan -> writeExecutionPlan(servicePath, keyedPlan.getResourceSuffix(), getKeyPlan(keyPlans, keyedPlan.getKey(), servicePath)));
    }

    private static SingleExecutionPlan getKeyPlan(Map<String, SingleExecutionPlan> keyPlans, String key, String servicePath)
    {
        SingleExecutionPlan keyPlan = keyPlans.get(key);
        if (keyPlan == null)
        {
            throw new IllegalStateException("No execution plan for key '" + key + "' of " + servicePath);
        }
        return keyPlan;
    }

    private void writeExecutionPlan(String servicePath, String resourceSuffix, ExecutionPlan plan)
    {
        Path filePath = getExecutionPlanResourcePath(servicePath, resourceSuffix);
        LOGGER.debug("Writing execution plan for {} to {}", servicePath, filePath);
        try
        {
            Files.createDirectories(filePath.getParent());
            try (Writer writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW))
            {
                this.objectMapper.writeValue(writer, plan);
            }
            catch (FileAlreadyExistsException e)
            {
                try
                {
                    if (Arrays.equals(this.objectMapper.writeValueAsBytes(plan), Files.readAllBytes(filePath)))
                    {
                        // It's ok if the file already exists, as long as it has the content we want
                        LOGGER.debug("{} already exists, but content is as expected", filePath);
                        return;
                    }
                }
                catch (Exception suppress)
                {
                    e.addSuppressed(suppress);
                }
                throw e;
            }
        }
        catch (IOException e)
        {
            LOGGER.error("Error writing {}", filePath, e);
            throw new UncheckedIOException(e);
        }
        catch (Exception e)
        {
            LOGGER.error("Error writing {}", filePath, e);
            throw e;
        }
        LOGGER.debug("Finished writing execution plan for {} to {}", servicePath, filePath);
    }

    private void writeJavaClass(GeneratedJavaCode generatedJavaClass)
    {
        Path filePath = this.javaSourceOutputDirectory.resolve(getJavaSourceFileRelativePath(generatedJavaClass.getClassName()));
        LOGGER.debug("Writing Java class to {}", filePath);
        try
        {
            Files.createDirectories(filePath.getParent());
            try (Writer writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW))
            {
                writer.write(generatedJavaClass.getText());
            }
            catch (FileAlreadyExistsException e)
            {
                try
                {
                    if (Arrays.equals(generatedJavaClass.getText().getBytes(StandardCharsets.UTF_8), Files.readAllBytes(filePath)))
                    {
                        // It's ok if the file already exists, as long as it has the content we want
                        LOGGER.debug("{} already exists, but content is as expected", filePath);
                        return;
                    }
                }
                catch (Exception suppress)
                {
                    e.addSuppressed(suppress);
                }
                throw e;
            }
        }
        catch (IOException e)
        {
            LOGGER.error("Error writing {}", filePath, e);
            throw new UncheckedIOException(e);
        }
        catch (Exception e)
        {
            LOGGER.error("Error writing {}", filePath, e);
            throw e;
        }
        LOGGER.debug("Finished writing {}", filePath);
    }

    private void writeServiceProviderConfigFile(ListIterable<String> serviceClassNames)
    {
        Path filePath = getServiceRunnerProviderConfigurationFilePath();
        LOGGER.debug("Writing service provider configuration {}: {}", filePath, serviceClassNames);
        try
        {
            Files.createDirectories(filePath.getParent());
            try
            {
                Files.write(filePath, serviceClassNames.makeString("", "\n", "\n").getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
                LOGGER.debug("Finished writing service provider configuration {}", filePath);
            }
            catch (FileAlreadyExistsException e)
            {
                LOGGER.debug("{} exists, updating", filePath);
                MutableSet<String> allServiceClassNames = Sets.mutable.withAll(serviceClassNames);
                try (BufferedReader reader = Files.newBufferedReader(filePath, StandardCharsets.UTF_8))
                {
                    String line;
                    while ((line = reader.readLine()) != null)
                    {
                        allServiceClassNames.add(line.trim());
                    }
                }
                Files.write(filePath, allServiceClassNames.toSortedList().makeString("", "\n", "\n").getBytes(StandardCharsets.UTF_8), StandardOpenOption.TRUNCATE_EXISTING);
                LOGGER.debug("Finished updating service provider configuration {}", filePath);
            }
        }
        catch (IOException e)
        {
            LOGGER.error("Error writing service provider configuration {}", filePath, e);
            throw new UncheckedIOException(e);
        }
        catch (Exception e)
        {
            LOGGER.error("Error writing service provider configuration {}", filePath, e);
            throw e;
        }
    }

    private Path getExecutionPlanResourcePath(String servicePath, String resourceSuffix)
    {
        return this.resourceOutputDirectory.resolve(getExecutionPlanRelativePath(servicePath, resourceSuffix, this.resourceOutputDirectory.getFileSystem().getSeparator()));
    }

    private Path getServiceRunnerProviderConfigurationFilePath()
    {
        String separator = this.resourceOutputDirectory.getFileSystem().getSeparator();
        String relativePath = "META-INF" + separator + "services" + separator + ServiceRunner.class.getCanonicalName();
        return this.resourceOutputDirectory.resolve(relativePath);
    }

    private String getExecutionPlanResourceName(String servicePath)
    {
        return getExecutionPlanRelativePath(servicePath, null, "/");
    }

    private String getExecutionPlanRelativePath(String servicePath, String resourceSuffix, String separator)
    {
        StringBuilder builder = new StringBuilder("plans").append(separator);
        if (this.packagePrefix != null)
        {
            appendReplacingDelimiter(builder, this.packagePrefix, ".", separator).append(separator);
        }
        appendReplacingDelimiter(builder, servicePath, EntityPaths.PACKAGE_SEPARATOR, separator);
        if (resourceSuffix != null)
        {
            builder.append(resourceSuffix);
        }
        return builder.append(".json").toString();
    }

    private String getJavaSourceFileRelativePath(String javaClassName)
    {
        return javaClassName.replace(".", this.javaSourceOutputDirectory.getFileSystem().getSeparator()) + JavaFileObject.Kind.SOURCE.extension;
    }

    private ExecClassNamesAndEnumerations generate(FunctionJar functionJar)
    {
        long start = System.nanoTime();
        String functionJarPath = functionJar.getPath();
        LOGGER.info("Starting generation for {}", functionJarPath);
        Root_meta_external_function_activator_functionJar_FunctionJar h = (Root_meta_external_function_activator_functionJar_FunctionJar) Root_meta_pure_functions_meta_pathToElement_String_1__PackageableElement_1_(functionJarPath, pureModel.getExecutionSupport());
        // Validate service parameter types and collect enumerations to generate
        ListIterable<Enumeration<? extends Enum>> enumerations = validateFunctionJarParameterTypes(functionJar);

        // Generate plan
        ExecutionPlan plan = FunctionJarArtifactGenerator.generatePlan(this.pureModel, h, this.pureModelContextData, this.clientVersion, (PureModel pureModel) -> PureCoreExtensionLoader.extensions().flatCollect(e -> e.extraPureCoreExtensions(pureModel.getExecutionSupport())));

        // Write any Java classes from the plan, then remove them from the plan
        LOGGER.debug("Writing Java source files from plan for {}", functionJarPath);
        JavaSourceHelper.writeJavaSourceFiles(this.javaSourceOutputDirectory, plan);
        LOGGER.debug("Finished writing Java source files from plan for {}", functionJarPath);
        JavaSourceHelper.removeJavaImplementationClasses(plan);

        // Generate execution class for service
        LOGGER.debug("Starting generating main function jar execution class for {}", functionJarPath);
        GeneratedJavaCode generatedJavaClass = ServiceExecutionClassGenerator.newGenerator(this.packagePrefix)
                .withPlanResourceName(getExecutionPlanResourceName(functionJarPath))
                .withFunctionJar(functionJar, this.pureModelContextData)
                .generate();
        LOGGER.debug("Finished generating main function jar execution class for {}", functionJarPath);

        // Write plan resource and execution class
        LOGGER.debug("Starting writing execution plan for {}", functionJarPath);
        writeExecutionPlan(functionJarPath, plan);
        LOGGER.debug("Finished writing execution plan for {}", functionJarPath);
        LOGGER.debug("Starting writing main function jar execution class for {}: {}", functionJarPath, generatedJavaClass.getClassName());
        writeJavaClass(generatedJavaClass);
        LOGGER.debug("Finished writing main function jar execution class for {}: {}", functionJarPath, generatedJavaClass.getClassName());

        ExecClassNamesAndEnumerations execClassNamesAndEnums = new ExecClassNamesAndEnumerations(generatedJavaClass.getClassName(), enumerations);
        if (LOGGER.isInfoEnabled())
        {
            long end = System.nanoTime();
            LOGGER.info("Finished generation for {} ({}s)", functionJarPath, String.format("%.9f", (end - start) / 1_000_000_000.0));
        }
        return execClassNamesAndEnums;
    }

    private ListIterable<Enumeration<? extends Enum>> validateVariable(List<Variable> variables)
    {
        MutableList<Enumeration<? extends Enum>> enumerations = Lists.mutable.empty();
        MutableSet<String> enumerationPaths = Sets.mutable.empty();
        variables.forEach(var ->
        {
            String type = ((PackageableType)var.genericType.rawType).fullPath;
            if (!PrimitiveUtilities.isPrimitiveTypeName(type) && !enumerationPaths.contains(type))
            {
                Enumeration<? extends Enum> enumeration;
                try
                {
                    enumeration = this.pureModel.getEnumeration(type, var.sourceInformation);
                }
                catch (EngineException e)
                {
                    throw new RuntimeException("Invalid type for parameter '" + var.name + "': " + type, e);
                }
                enumerations.add(enumeration);
                enumerationPaths.add(type);
            }
        });
        return enumerations;
    }

    public static List<Variable> getFunctionJarParameters(FunctionJar functionJar, PureModelContextData pureModelContextData)
    {
        try
        {
            // get functionJar function's path in order to get parameters
            String path = functionJar.function.path;

            String newPath = FunctionDescriptor.functionDescriptorToId(path);

            // Extract elements from pureModelContextData
            List<PackageableElement> elements = pureModelContextData.getElements();
            Function ret = null;

            for (PackageableElement ele: elements)
            {
                if (ele instanceof Function && (ele.getPath().equals(newPath)))
                {
                    ret = (Function)ele;
                    break;
                }
            }
            if (ret != null)
            {
                return ret.parameters;
            }
            return Lists.mutable.empty();
        }
        catch (Exception e)
        {
            LOGGER.info("Invalid function path");
            throw new RuntimeException(e);
        }
    }

    private ListIterable<Enumeration<? extends Enum>> validateFunctionJarParameterTypes(FunctionJar functionJar)
    {
        return validateVariable(getFunctionJarParameters(functionJar, this.pureModelContextData));
    }

    private ListIterable<Enumeration<? extends Enum>> validateServiceParameterTypes(Service service)
    {
        if (!(service.execution instanceof PureExecution))
        {
            throw new RuntimeException("Only services with PureExecution are supported");
        }

        return validateVariable(((PureExecution) service.execution).func.parameters);
    }

    private static class ExecClassNamesAndEnumerations
    {
        private final MutableList<String> executionClassNames;
        private final MutableSet<Enumeration<? extends Enum>> enumerations;

        private ExecClassNamesAndEnumerations(MutableList<String> executionClassNames, MutableSet<Enumeration<? extends Enum>> enumerations)
        {
            this.executionClassNames = executionClassNames;
            this.enumerations = enumerations;
        }

        private ExecClassNamesAndEnumerations(String executionClassName, Iterable<? extends Enumeration<? extends Enum>> enumerations)
        {
            this(Lists.mutable.with(executionClassName), Sets.mutable.withAll(enumerations));
        }

        static ExecClassNamesAndEnumerations merge(ExecClassNamesAndEnumerations left, ExecClassNamesAndEnumerations right)
        {
            if (left == null)
            {
                return right;
            }
            if (right == null)
            {
                return left;
            }

            if ((left.executionClassNames.size() >= right.executionClassNames.size()) && (left.enumerations.size() >= right.enumerations.size()))
            {
                left.executionClassNames.addAll(right.executionClassNames);
                left.enumerations.addAll(right.enumerations);
                return left;
            }
            if ((right.executionClassNames.size() >= left.executionClassNames.size()) && (right.enumerations.size() >= left.enumerations.size()))
            {
                right.executionClassNames.addAll(left.executionClassNames);
                right.enumerations.addAll(left.enumerations);
                return right;
            }

            MutableList<String> newExecutionClassNames = (left.executionClassNames.size() >= right.executionClassNames.size()) ?
                    left.executionClassNames.withAll(right.executionClassNames) :
                    right.executionClassNames.withAll(left.executionClassNames);
            MutableSet<Enumeration<? extends Enum>> newEnumerations = (left.enumerations.size() >= right.enumerations.size()) ?
                    left.enumerations.withAll(right.enumerations) :
                    right.enumerations.withAll(left.enumerations);
            return new ExecClassNamesAndEnumerations(newExecutionClassNames, newEnumerations);
        }
    }

    private static StringBuilder appendReplacingDelimiter(StringBuilder builder, String string, String delimiter, String replacement)
    {
        if (replacement.equals(delimiter))
        {
            return builder.append(string);
        }

        int index = string.indexOf(delimiter);
        if (index == -1)
        {
            return builder.append(string);
        }

        if (replacement.length() >= delimiter.length())
        {
            builder.ensureCapacity(builder.length() + string.length());
        }
        builder.append(string, 0, index).append(replacement);

        int start = index + delimiter.length();
        while ((index = string.indexOf(delimiter, start)) != -1)
        {
            builder.append(string, start, index).append(replacement);
            start = index + delimiter.length();
        }
        return builder.append(string, start, string.length());
    }

    static JsonMapper getDefaultJsonMapper()
    {
        JsonMapper jsonMapper = PureProtocolObjectMapperFactory.withPureProtocolExtensions(JsonMapper.builder()
                .enable(SerializationFeature.INDENT_OUTPUT)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
                .disable(StreamWriteFeature.AUTO_CLOSE_TARGET)
                .disable(StreamReadFeature.AUTO_CLOSE_SOURCE)
                .serializationInclusion(JsonInclude.Include.NON_NULL)
                .build());
        // plans have no depth we can bound, so lift Jackson's default write nesting limit
        jsonMapper.getFactory().setStreamWriteConstraints(StreamWriteConstraints.builder().maxNestingDepth(Integer.MAX_VALUE).build());
        return jsonMapper;
    }

    private static Service validateService(Service service)
    {
        Objects.requireNonNull(service, "service may not be null");
        if ((service.name == null) || service.name.isEmpty())
        {
            throw new IllegalArgumentException("Service must have non-empty name");
        }
        if ((service._package == null) || service._package.isEmpty())
        {
            throw new IllegalArgumentException("Invalid service path (missing package): " + service.name);
        }
        return service;
    }

    private static String canonicalizePackagePrefix(String packagePrefix)
    {
        if ((packagePrefix == null) || packagePrefix.isEmpty())
        {
            return null;
        }
        if (!SourceVersion.isName(packagePrefix))
        {
            throw new IllegalArgumentException("Invalid package prefix: \"" + packagePrefix + "\"");
        }
        return packagePrefix;
    }

    private static String resolveClientVersion(String clientVersion)
    {
        return (clientVersion == null) ? PureClientVersions.production : clientVersion;
    }

    public static Builder newBuilder()
    {
        return new Builder();
    }

    public static class Builder
    {
        private final MutableList<Service> services = Lists.mutable.empty();
        private final MutableList<FunctionJar> functionJars = Lists.mutable.empty();
        private PureModel pureModel;
        private PureModelContextData pureModelContextData;
        private String packagePrefix;
        private Path javaSourceOutputDirectory;
        private Path resourceOutputDirectory;
        private JsonMapper jsonMapper;
        private final MutableList<PlanGeneratorExtension> planGeneratorExtensions = Lists.mutable.empty();
        private final MutableList<LegendPureCoreExtension> pureCoreExtensions = Lists.mutable.empty();
        private String clientVersion;
        private int parallelism = 1;

        private Builder()
        {
        }

        public Builder withService(Service service)
        {
            this.services.add(validateService(service));
            return this;
        }

        public Builder withFunctionJar(FunctionJar functionJar)
        {
            this.functionJars.add(functionJar);
            return this;
        }

        public Builder withServices(Iterable<? extends Service> services)
        {
            services.forEach(this::withService);
            return this;
        }

        public Builder withFunctionJars(Iterable<? extends FunctionJar> functionJars)
        {
            functionJars.forEach(this::withFunctionJar);
            return this;
        }

        public Builder withPureModel(PureModel pureModel)
        {
            this.pureModel = pureModel;
            return this;
        }

        public Builder withPureModelContextData(PureModelContextData pureModelContextData)
        {
            this.pureModelContextData = pureModelContextData;
            return this;
        }

        public Builder withPackagePrefix(String packagePrefix)
        {
            this.packagePrefix = canonicalizePackagePrefix(packagePrefix);
            return this;
        }

        public Builder withJavaSourceOutputDirectory(Path directory)
        {
            this.javaSourceOutputDirectory = directory;
            return this;
        }

        public Builder withResourceOutputDirectory(Path directory)
        {
            this.resourceOutputDirectory = directory;
            return this;
        }

        public Builder withOutputDirectories(Path javaSourceOutputDirectory, Path resourceOutputDirectory)
        {
            return withJavaSourceOutputDirectory(javaSourceOutputDirectory)
                    .withResourceOutputDirectory(resourceOutputDirectory);
        }

        public Builder withJsonMapper(JsonMapper jsonMapper)
        {
            this.jsonMapper = jsonMapper;
            return this;
        }

        public Builder withPlanGeneratorExtension(PlanGeneratorExtension extension)
        {
            this.planGeneratorExtensions.add(Objects.requireNonNull(extension));
            return this;
        }

        public Builder withPlanGeneratorExtensions(Iterable<? extends PlanGeneratorExtension> extensions)
        {
            extensions.forEach(this::withPlanGeneratorExtension);
            return this;
        }

        public Builder withPureCoreExtension(LegendPureCoreExtension extension)
        {
            this.pureCoreExtensions.add(Objects.requireNonNull(extension));
            return this;
        }

        public Builder withPureCoreExtensions(Iterable<? extends LegendPureCoreExtension> extensions)
        {
            extensions.forEach(this::withPureCoreExtension);
            return this;
        }

        public Builder withClientVersion(String clientVersion)
        {
            this.clientVersion = clientVersion;
            return this;
        }

        public Builder withParallelism(int parallelism)
        {
            this.parallelism = parallelism;
            return this;
        }

        /**
         * @deprecated Use {@link #withParallelism(int)} instead. The pool argument is ignored
         * except for its {@link ForkJoinPool#getParallelism() parallelism} level; engine owns the
         * fork-join pool lifecycle and applies its own worker-thread context class loader guard.
         */
        @Deprecated
        public Builder withExecutorService(ForkJoinPool executorService)
        {
            this.parallelism = (executorService == null) ? 1 : executorService.getParallelism();
            return this;
        }

        public ServiceExecutionGenerator build()
        {
            Objects.requireNonNull(this.pureModel, "PureModel may not be null");
            Objects.requireNonNull(this.javaSourceOutputDirectory, "Java source output directory may not be null");
            Objects.requireNonNull(this.resourceOutputDirectory, "resource output directory may not be null");

            String resolvedClientVersion = resolveClientVersion(this.clientVersion);

            ExecutionSupport execSupport = this.pureModel.getExecutionSupport();
            MutableList<PlanTransformer> transformers = this.planGeneratorExtensions.flatCollect(PlanGeneratorExtension::getExtraPlanTransformers);
            MutableList<? extends Root_meta_pure_extension_Extension> extensions = this.pureCoreExtensions.flatCollect(ext -> ext.extraPureCoreExtensions(execSupport));
            if (extensions.notEmpty())
            {
                // This is a workaround for the fact that meta::pure::extension::Extension.serializerExtension(String[1]) is not thread safe
                extensions.forEach(ext -> ext.serializerExtension(resolvedClientVersion, execSupport));
            }

            return new ServiceExecutionGenerator(
                    this.services,
                    this.functionJars,
                    this.pureModel,
                    this.pureModelContextData,
                    this.packagePrefix,
                    this.javaSourceOutputDirectory,
                    this.resourceOutputDirectory,
                    this.jsonMapper,
                    resolvedClientVersion,
                    extensions.toImmutable(),
                    transformers.toImmutable(),
                    this.parallelism);
        }
    }

    @Deprecated
    public static ServiceExecutionGenerator newGenerator(Service service, PureModel pureModel, String packagePrefix, Path javaSourceOutputDirectory, Path resourceOutputDirectory)
    {
        return newBuilder()
                .withService(service)
                .withPureModel(pureModel)
                .withPackagePrefix(packagePrefix)
                .withOutputDirectories(javaSourceOutputDirectory, resourceOutputDirectory)
                .build();
    }

    @Deprecated
    public static ServiceExecutionGenerator newGenerator(Service service, FunctionJar functionJar, PureModel pureModel, PureModelContextData pureModelContextData, String packagePrefix, Path javaSourceOutputDirectory, Path resourceOutputDirectory, JsonMapper jsonMapper, RichIterable<? extends Root_meta_pure_extension_Extension> extensions, Iterable<? extends PlanTransformer> transformers, String clientVersion)
    {
        return new ServiceExecutionGenerator(
                Lists.immutable.with(validateService(service)),
                Lists.immutable.with(functionJar),
                pureModel,
                pureModelContextData,
                packagePrefix,
                javaSourceOutputDirectory,
                resourceOutputDirectory,
                jsonMapper,
                resolveClientVersion(clientVersion),
                extensions,
                transformers,
                1);
    }
}
