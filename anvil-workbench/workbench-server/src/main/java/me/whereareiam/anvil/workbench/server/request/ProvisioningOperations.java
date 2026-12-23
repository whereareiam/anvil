package me.whereareiam.anvil.workbench.server.request;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.api.PreparedWorkspace;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRequest;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.protocol.artifact.model.ArtifactDocument;
import me.whereareiam.anvil.workbench.protocol.artifact.model.ArtifactRequest;
import me.whereareiam.anvil.workbench.protocol.artifact.model.ObtainArtifact;
import me.whereareiam.anvil.workbench.protocol.artifact.model.ObtainedArtifact;
import me.whereareiam.anvil.workbench.protocol.artifact.model.ReadArtifact;
import me.whereareiam.anvil.workbench.protocol.file.model.CheckFile;
import me.whereareiam.anvil.workbench.protocol.file.model.DeleteFile;
import me.whereareiam.anvil.workbench.protocol.file.model.FileBytes;
import me.whereareiam.anvil.workbench.protocol.file.model.FileContent;
import me.whereareiam.anvil.workbench.protocol.file.model.FileDeletion;
import me.whereareiam.anvil.workbench.protocol.file.model.FileNames;
import me.whereareiam.anvil.workbench.protocol.file.model.FilePresence;
import me.whereareiam.anvil.workbench.protocol.file.model.FileRequest;
import me.whereareiam.anvil.workbench.protocol.file.model.ListFiles;
import me.whereareiam.anvil.workbench.protocol.file.model.ReadFile;
import me.whereareiam.anvil.workbench.protocol.file.model.ReadFileBytes;
import me.whereareiam.anvil.workbench.protocol.file.model.WriteFile;
import me.whereareiam.anvil.workbench.protocol.java.model.InspectJava;
import me.whereareiam.anvil.workbench.protocol.java.model.InspectJavaSource;
import me.whereareiam.anvil.workbench.protocol.java.model.InspectedJava;
import me.whereareiam.anvil.workbench.protocol.java.model.JavaRequest;
import me.whereareiam.anvil.workbench.protocol.java.model.ResolveJava;
import me.whereareiam.anvil.workbench.protocol.java.model.ResolvedJava;
import me.whereareiam.anvil.workbench.protocol.java.model.ValidateJava;
import me.whereareiam.anvil.workbench.protocol.model.Done;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import me.whereareiam.anvil.workbench.protocol.workspace.model.DeleteRunDirectory;
import me.whereareiam.anvil.workbench.protocol.workspace.model.FinishRunDirectory;
import me.whereareiam.anvil.workbench.protocol.workspace.model.FinishWorkspace;
import me.whereareiam.anvil.workbench.protocol.workspace.model.LaidOutWorkspaces;
import me.whereareiam.anvil.workbench.protocol.workspace.model.LayoutWorkspaces;
import me.whereareiam.anvil.workbench.protocol.workspace.model.PrepareWorkspace;
import me.whereareiam.anvil.workbench.protocol.workspace.model.PreparedWorkspaceHandle;
import me.whereareiam.anvil.workbench.protocol.workspace.model.RecreateRunDirectory;
import me.whereareiam.anvil.workbench.protocol.workspace.model.RefreshWorkspace;
import me.whereareiam.anvil.workbench.protocol.workspace.model.WorkspaceProvisioningRequest;
import me.whereareiam.anvil.workbench.server.session.HandleKind;
import me.whereareiam.anvil.workbench.server.session.Handles;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Answers an engine's requests about the workbench's artifacts, Java installations, workspaces and process files.
 */
@RequiredArgsConstructor
final class ProvisioningOperations {
	private final @NotNull Workbench workbench;
	private final @NotNull Handles handles;
	private final @NotNull EnginePaths paths;

	@NotNull WorkbenchAnswer artifact(@NotNull ArtifactRequest<?> request) {
		return switch (request) {
			case ObtainArtifact obtain -> new ObtainedArtifact(workbench.artifacts().obtain(obtain.uri(),
					paths.cached(obtain.destination()), obtain.sha256()));
			case ReadArtifact read -> new ArtifactDocument(workbench.artifacts().read(read.uri()));
		};
	}

	@NotNull WorkbenchAnswer java(@NotNull JavaRequest<?> request) {
		return switch (request) {
			case ResolveJava resolve -> {
				paths.requireLocalExecution();
				yield new ResolvedJava(workbench.java().resolve(resolve.requirement(), paths.java(resolve.source())));
			}
			case InspectJavaSource inspect -> new InspectedJava(workbench.java().inspect(paths.java(inspect.source())).orElse(null));
			case InspectJava inspect -> new InspectedJava(workbench.java().inspect(inspect.properties(), inspect.executable()));
			case ValidateJava validate -> {
				workbench.java().validate(validate.installation(), validate.requirement());
				yield new Done();
			}
		};
	}

	/**
	 * Answers a workspace request; text assets arrive filled in by the engine, where their placeholders resolve.
	 */
	@NotNull WorkbenchAnswer workspace(@NotNull WorkspaceProvisioningRequest<?> request) {
		var workspaces = workbench.workspaces();
		return switch (request) {
			case LayoutWorkspaces layout -> new LaidOutWorkspaces(workspaces.layout(paths.work(layout.root()), layout.scenario()));
			case PrepareWorkspace prepare -> {
				prepare.plan().assets().forEach(asset -> paths.source(asset.source()));
				PreparedWorkspace prepared = workspaces.prepare(WorkspaceRequest.builder()
						.root(paths.work(prepare.root()))
						.directory(paths.work(prepare.directory()))
						.process(prepare.process())
						.plan(prepare.plan())
						.providerDefaults(prepare.providerDefaults())
						.build());
				String handle = handles.register(HandleKind.WORKSPACE, prepared, () -> prepared.finish(false));
				yield new PreparedWorkspaceHandle(handle, prepared.workspace());
			}
			case RefreshWorkspace refresh -> {
				refresh.refresh().assets().forEach(asset -> paths.source(asset.source()));
				handles.get(refresh.handle(), HandleKind.WORKSPACE).refresh(refresh.refresh());
				yield new Done();
			}
			case FinishWorkspace finish -> {
				PreparedWorkspace prepared = handles.remove(finish.handle(), HandleKind.WORKSPACE);
				if (prepared != null) prepared.finish(finish.successful());
				yield new Done();
			}
			case RecreateRunDirectory recreate -> {
				workspaces.recreateRunDirectory(paths.work(recreate.root()), paths.work(recreate.directory()));
				yield new Done();
			}
			case FinishRunDirectory finish -> {
				workspaces.finishRunDirectory(paths.work(finish.root()), paths.work(finish.directory()),
						finish.successful(), finish.keepFailed());
				yield new Done();
			}
			case DeleteRunDirectory delete -> {
				workspaces.deleteRunDirectory(paths.work(delete.root()), paths.work(delete.directory()));
				yield new Done();
			}
		};
	}

	@NotNull WorkbenchAnswer file(@NotNull FileRequest<?> request) throws IOException {
		return switch (request) {
			case CheckFile check -> new FilePresence(files(check.workspace()).exists(check.path()));
			case ReadFile read -> new FileContent(files(read.workspace()).read(read.path()));
			case ReadFileBytes read -> new FileBytes(files(read.workspace()).readBytes(read.path()));
			case WriteFile write -> {
				files(write.workspace()).write(write.path(), write.content());
				yield new Done();
			}
			case ListFiles list -> new FileNames(files(list.workspace()).list(list.path()));
			case DeleteFile delete -> new FileDeletion(files(delete.workspace()).delete(delete.path()));
		};
	}

	private ProcessFiles files(Path workspace) {
		return workbench.workspaces().files(paths.work(workspace));
	}
}
