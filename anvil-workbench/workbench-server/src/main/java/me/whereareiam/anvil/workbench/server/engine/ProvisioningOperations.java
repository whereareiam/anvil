package me.whereareiam.anvil.workbench.server.engine;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.api.PreparedWorkspace;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRequest;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.protocol.model.Done;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import me.whereareiam.anvil.workbench.protocol.model.artifact.ArtifactDocument;
import me.whereareiam.anvil.workbench.protocol.model.artifact.ArtifactRequest;
import me.whereareiam.anvil.workbench.protocol.model.artifact.ObtainArtifact;
import me.whereareiam.anvil.workbench.protocol.model.artifact.ObtainedArtifact;
import me.whereareiam.anvil.workbench.protocol.model.artifact.ReadArtifact;
import me.whereareiam.anvil.workbench.protocol.model.file.CheckFile;
import me.whereareiam.anvil.workbench.protocol.model.file.DeleteFile;
import me.whereareiam.anvil.workbench.protocol.model.file.FileBytes;
import me.whereareiam.anvil.workbench.protocol.model.file.FileContent;
import me.whereareiam.anvil.workbench.protocol.model.file.FileDeletion;
import me.whereareiam.anvil.workbench.protocol.model.file.FileNames;
import me.whereareiam.anvil.workbench.protocol.model.file.FilePresence;
import me.whereareiam.anvil.workbench.protocol.model.file.FileRequest;
import me.whereareiam.anvil.workbench.protocol.model.file.ListFiles;
import me.whereareiam.anvil.workbench.protocol.model.file.ReadFile;
import me.whereareiam.anvil.workbench.protocol.model.file.ReadFileBytes;
import me.whereareiam.anvil.workbench.protocol.model.file.WriteFile;
import me.whereareiam.anvil.workbench.protocol.model.java.InspectJava;
import me.whereareiam.anvil.workbench.protocol.model.java.InspectJavaSource;
import me.whereareiam.anvil.workbench.protocol.model.java.InspectedJava;
import me.whereareiam.anvil.workbench.protocol.model.java.JavaRequest;
import me.whereareiam.anvil.workbench.protocol.model.java.ResolveJava;
import me.whereareiam.anvil.workbench.protocol.model.java.ResolvedJava;
import me.whereareiam.anvil.workbench.protocol.model.java.ValidateJava;
import me.whereareiam.anvil.workbench.protocol.model.workspace.DeleteRunDirectory;
import me.whereareiam.anvil.workbench.protocol.model.workspace.FinishRunDirectory;
import me.whereareiam.anvil.workbench.protocol.model.workspace.FinishWorkspace;
import me.whereareiam.anvil.workbench.protocol.model.workspace.LaidOutWorkspaces;
import me.whereareiam.anvil.workbench.protocol.model.workspace.LayoutWorkspaces;
import me.whereareiam.anvil.workbench.protocol.model.workspace.PrepareWorkspace;
import me.whereareiam.anvil.workbench.protocol.model.workspace.PreparedWorkspaceHandle;
import me.whereareiam.anvil.workbench.protocol.model.workspace.RecreateRunDirectory;
import me.whereareiam.anvil.workbench.protocol.model.workspace.RefreshWorkspace;
import me.whereareiam.anvil.workbench.protocol.model.workspace.WorkspaceProvisioningRequest;
import me.whereareiam.anvil.workbench.server.handle.HandleKind;
import me.whereareiam.anvil.workbench.server.handle.Handles;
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
	private final @NotNull String owner;

	@NotNull WorkbenchAnswer artifact(@NotNull ArtifactRequest<?> request) {
		return switch (request) {
			case ObtainArtifact obtain -> new ObtainedArtifact(workbench.artifacts().obtain(obtain.uri(), obtain.destination(),
					obtain.sha256()));
			case ReadArtifact read -> new ArtifactDocument(workbench.artifacts().read(read.uri()));
		};
	}

	@NotNull WorkbenchAnswer java(@NotNull JavaRequest<?> request) {
		return switch (request) {
			case ResolveJava resolve -> new ResolvedJava(workbench.java().resolve(resolve.requirement(), resolve.source()));
			case InspectJavaSource inspect -> new InspectedJava(workbench.java().inspect(inspect.source()).orElse(null));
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
			case LayoutWorkspaces layout -> new LaidOutWorkspaces(workspaces.layout(layout.root(), layout.scenario()));
			case PrepareWorkspace prepare -> {
				PreparedWorkspace prepared = workspaces.prepare(WorkspaceRequest.builder()
						.root(prepare.root())
						.directory(prepare.directory())
						.process(prepare.process())
						.plan(prepare.plan())
						.providerDefaults(prepare.providerDefaults())
						.build());
				String handle = handles.register(owner, HandleKind.WORKSPACE, prepared, () -> prepared.finish(false));
				yield new PreparedWorkspaceHandle(handle, prepared.workspace());
			}
			case RefreshWorkspace refresh -> {
				handles.get(owner, refresh.handle(), HandleKind.WORKSPACE).refresh(refresh.refresh());
				yield new Done();
			}
			case FinishWorkspace finish -> {
				PreparedWorkspace prepared = handles.remove(owner, finish.handle(), HandleKind.WORKSPACE);
				if (prepared != null) prepared.finish(finish.successful());
				yield new Done();
			}
			case RecreateRunDirectory recreate -> {
				workspaces.recreateRunDirectory(recreate.root(), recreate.directory());
				yield new Done();
			}
			case FinishRunDirectory finish -> {
				workspaces.finishRunDirectory(finish.root(), finish.directory(), finish.successful(), finish.keepFailed());
				yield new Done();
			}
			case DeleteRunDirectory delete -> {
				workspaces.deleteRunDirectory(delete.root(), delete.directory());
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
		return workbench.workspaces().files(workspace);
	}
}
