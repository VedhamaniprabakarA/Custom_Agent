'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('vjApi', {
  getConstants: () => ipcRenderer.invoke('app:getConstants'),
  refreshModels: () => ipcRenderer.invoke('models:refresh'),
  listExternalModels: () => ipcRenderer.invoke('models:listExternal'),
  saveExternalModel: (payload) => ipcRenderer.invoke('models:saveExternal', payload),
  removeExternalModel: (index) => ipcRenderer.invoke('models:removeExternal', index),
  completeChat: (model, messages) => ipcRenderer.invoke('chat:complete', { model, messages }),
  toolResultMessage: (model, call, result) =>
    ipcRenderer.invoke('chat:toolResult', { model, call, result }),
  executeAction: (name, args) => ipcRenderer.invoke('action:execute', { name, args }),
  closeBrowser: () => ipcRenderer.invoke('browser:close'),
  onBrowserStatus: (callback) => {
    const listener = (_event, status) => callback(status);
    ipcRenderer.on('browser:status', listener);
    return () => ipcRenderer.removeListener('browser:status', listener);
  },
});
