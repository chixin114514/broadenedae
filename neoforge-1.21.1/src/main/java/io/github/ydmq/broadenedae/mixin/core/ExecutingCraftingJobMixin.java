package io.github.ydmq.broadenedae.mixin.core;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.api.crafting.IPatternDetails;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.pattern.AEProcessingPattern;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternDetailsExpander;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternScalingSupport;

@Mixin(value = ExecutingCraftingJob.class, priority = 500, remap = false)
public abstract class ExecutingCraftingJobMixin {
    @Shadow
    @Final
    private Map<IPatternDetails, Object> tasks;

    @Unique
    private static final Constructor<?> broadenedae$TASK_PROGRESS_CONSTRUCTOR = broadenedae$resolveTaskProgressConstructor();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void broadenedae$rewriteWrappedTaskProgress(CallbackInfo ci) {
        if (this.tasks.isEmpty()) {
            return;
        }

        var rewrittenTasks = new LinkedHashMap<IPatternDetails, Long>(this.tasks.size());
        for (var entry : this.tasks.entrySet()) {
            long taskExecutions = broadenedae$getTaskExecutions(entry.getValue());
            if (taskExecutions <= 0L) {
                continue;
            }

            broadenedae$rewriteTaskExecutions(rewrittenTasks, entry.getKey(), taskExecutions);
        }

        if (broadenedae$matchesCurrentTasks(rewrittenTasks)) {
            return;
        }

        this.tasks.clear();
        rewrittenTasks.forEach((pattern, taskExecutions) -> this.tasks.put(pattern,
                broadenedae$newTaskProgress(taskExecutions)));
        BroadenedAeMod.LOGGER.debug("WPAE executingTaskRewrite={}.",
                broadenedae$describeTaskMap(rewrittenTasks));
    }

    @Unique
    private void broadenedae$rewriteTaskExecutions(Map<IPatternDetails, Long> rewrittenTasks, IPatternDetails details,
            long taskExecutions) {
        if (taskExecutions <= 1L) {
            rewrittenTasks.merge(details, taskExecutions, Long::sum);
            return;
        }

        AEProcessingPattern basePattern = PatternDetailsExpander.unwrapToBaseProcessing(details);
        if (basePattern == null || !UniversalPatternScalingSupport.allowsScaling(details)) {
            rewrittenTasks.merge(details, taskExecutions, Long::sum);
            return;
        }

        int multiplierLimit = UniversalPatternScalingSupport.getScalingLimit(details);
        if (multiplierLimit > 1) {
            long scaledBatches = taskExecutions / multiplierLimit;
            long remainder = taskExecutions % multiplierLimit;

            if (scaledBatches > 0L) {
                IPatternDetails scaledBatchPattern = broadenedae$scaleTaskPattern(details, basePattern, multiplierLimit);
                if (scaledBatchPattern == details) {
                    rewrittenTasks.merge(details, taskExecutions, Long::sum);
                    return;
                }
                rewrittenTasks.merge(scaledBatchPattern, scaledBatches, Long::sum);
            }

            if (remainder > 1L) {
                IPatternDetails scaledRemainderPattern = broadenedae$scaleTaskPattern(details, basePattern, remainder);
                if (scaledRemainderPattern == details) {
                    rewrittenTasks.merge(details, taskExecutions, Long::sum);
                    return;
                }
                rewrittenTasks.merge(scaledRemainderPattern, 1L, Long::sum);
            } else if (remainder == 1L) {
                rewrittenTasks.merge(details, 1L, Long::sum);
            }
            return;
        }

        IPatternDetails scaledPattern = broadenedae$scaleTaskPattern(details, basePattern, taskExecutions);
        if (scaledPattern == details) {
            rewrittenTasks.merge(details, taskExecutions, Long::sum);
            return;
        }

        rewrittenTasks.merge(scaledPattern, 1L, Long::sum);
    }

    @Unique
    private static IPatternDetails broadenedae$scaleTaskPattern(IPatternDetails details, AEProcessingPattern basePattern,
            long multiplier) {
        var scaledBase = UniversalPatternScalingSupport.createScaledProcessingPattern(basePattern, multiplier);
        if (scaledBase == basePattern) {
            return details;
        }

        var scaledDetails = PatternDetailsExpander.restoreRequestedScaling(scaledBase, details);
        PatternDetailsExpander.copyScalingState(details, scaledDetails);
        return scaledDetails;
    }

    @Unique
    private boolean broadenedae$matchesCurrentTasks(Map<IPatternDetails, Long> rewrittenTasks) {
        if (this.tasks.size() != rewrittenTasks.size()) {
            return false;
        }

        for (var entry : this.tasks.entrySet()) {
            long currentExecutions = broadenedae$getTaskExecutions(entry.getValue());
            Long rewrittenExecutions = rewrittenTasks.get(entry.getKey());
            if (rewrittenExecutions == null || rewrittenExecutions.longValue() != currentExecutions) {
                return false;
            }
        }
        return true;
    }

    @Unique
    private static long broadenedae$getTaskExecutions(Object taskProgress) {
        return ((ExecutingCraftingJobTaskProgressAccessor) taskProgress).broadenedae$getValue();
    }

    @Unique
    private static Object broadenedae$newTaskProgress(long taskExecutions) {
        try {
            Object progress = broadenedae$TASK_PROGRESS_CONSTRUCTOR.newInstance();
            ((ExecutingCraftingJobTaskProgressAccessor) progress).broadenedae$setValue(taskExecutions);
            return progress;
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException exception) {
            throw new RuntimeException("Failed to create AE2 task progress", exception);
        }
    }

    @Unique
    private static Constructor<?> broadenedae$resolveTaskProgressConstructor() {
        try {
            Class<?> taskProgressClass = Class.forName("appeng.crafting.execution.ExecutingCraftingJob$TaskProgress");
            Constructor<?> constructor = taskProgressClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor;
        } catch (ClassNotFoundException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to resolve AE2 task progress constructor", exception);
        }
    }

    @Unique
    private static String broadenedae$describeTaskMap(Map<IPatternDetails, Long> tasks) {
        return tasks.entrySet().stream()
                .map(entry -> PatternDetailsExpander.describePattern(entry.getKey())
                        + "{times=" + entry.getValue()
                        + ",reqMult=" + broadenedae$getRequestedMultiplier(entry.getKey())
                        + ",primary=" + String.valueOf(entry.getKey().getPrimaryOutput())
                        + "}")
                .collect(Collectors.joining(", "));
    }

    @Unique
    private static long broadenedae$getRequestedMultiplier(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                return UniversalPatternScalingSupport.getRequestedMultiplier(current);
            }
            if (current instanceof io.github.ydmq.broadenedae.core.primaryoutput.StableResolvedPatternDetails stableResolvedPattern) {
                current = stableResolvedPattern.delegate();
                continue;
            }
            if (current instanceof io.github.ydmq.broadenedae.core.universalpattern.UniversalSlottedPatternDetails universalSlottedPattern) {
                current = universalSlottedPattern.delegate();
                continue;
            }
            if (current instanceof io.github.ydmq.broadenedae.core.primaryoutput.SlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }
            if (current instanceof io.github.ydmq.broadenedae.core.primaryoutput.WrappedPatternDetails wrappedPattern) {
                current = wrappedPattern.delegate();
                continue;
            }
            break;
        }
        return 1L;
    }
}
